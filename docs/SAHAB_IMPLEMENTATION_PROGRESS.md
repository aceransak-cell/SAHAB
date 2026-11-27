## P0 continuation — use the configured OEM Recents component instead of assuming SystemUI (2026-11-27)

- Revisited the previous SystemUI-only Recents assumption after checking AOSP's `config_recentsComponentName` configuration: the configured Overview component may be Launcher3 Quickstep or the SystemUI Recents activity.
- Added a best-effort lookup of the framework string resource `config_recentsComponentName` and parse its `ComponentName` package. `NavigationDestinationPostconditionPolicy` now requires the focused application window package to match that configured package, in addition to a changed destination and application-window type.
- The policy no longer treats `com.android.systemui` as a universal default. If the framework resource cannot be resolved, RECENTS remains unverified (fail closed).
- Added policy coverage for both `com.android.systemui` and `com.android.launcher3` configured destinations, mismatched package, missing configuration, unchanged screen, and wrong window type.
- This is a more portable OEM-aware contract, not proof that the OnePlus overlay exposes the resource or that its Recents surface is reported as an application window. That must be checked on the actual CPH2653 / OxygenOS build before claiming runtime support.
- External sources used to justify supporting both component families: AOSP framework configuration describes Launcher3 Quickstep as the default Recents component and SystemUI as the alternative; independent OxygenOS coverage documents its own Overview interface. References: https://android.googlesource.com/platform/frameworks/base/%2B/android16-qpr2-release/core/res/res/values/config.xml and https://www.androidauthority.com/oxygen-os-vs-one-ui-1090176/
- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.

## P0 continuation — detect a newly added message node instead of a boolean text match (2026-11-27)

- Found a false-negative in explicit SendMessage verification: the previous precondition was a Boolean "is this text already visible?" check. Sending a repeated identical message could never verify, even when the conversation correctly gained a second message bubble.
- Added `AccessibilityTextEditingController.visibleTextMatchCount`: a bounded (30 levels / 1,500 nodes) traversal that counts leaf-most visible, non-editable, non-password accessibility nodes whose text or content description matches the pending message. Parent containers that repeat a child's text are not counted. A missing root or truncated traversal returns `null`, never a partial count.
- Exposed the count through `SahabAccessibilityService`. The explicit send flow captures the count immediately before its one-shot dispatch, then captures it again after the wait, only if the same app is still foreground.
- `messageSendPostconditionVerified` now requires the after-count to be strictly greater than the before-count, in addition to the same package, the same active application window ID, a fresh screen signature, and a cleared composer. It deliberately does not require the global interaction generation to remain unchanged: that generation also invalidates on `TYPE_VIEW_SCROLLED`, which can be a normal consequence of a chat list auto-scrolling after send. Pinning the package and window preserves the destination boundary without rejecting that expected scroll. This permits an identical repeated message when a new matching accessibility node appears, while rejecting unchanged/decreased counts and incomplete trees.
- Added regression coverage for repeated identical text, first occurrence, unchanged/decreased counts, missing counts, package/window changes, missing signature, and uncleared composer.
- The evidence remains UI-only. A new matching node and cleared composer do not prove server acceptance, remote delivery, or recipient read status. The UI tree may also omit or merge message semantics; such cases remain ambiguous rather than falling back to OCR or a blind retry.
- External sources reviewed for this batch (independent / non-Android-platform sources):
  - OWASP MASTG UI hierarchy inspection: https://mas.owasp.org/MASTG/techniques/android/MASTG-TECH-0177/
  - Android Authority OxygenOS Recents observations: https://www.androidauthority.com/oxygen-os-vs-one-ui-1090176/
  - OnePlus Community OxygenOS UI reports: https://community.oneplus.com/thread/2022157206358589442
  - Endtest mobile locator strategies: https://endtest.io/docs/mobile-tests/finding-elements-in-mobile-applications
  - Sauce Labs Appium locator guidance: https://docs.saucelabs.com/mobile-apps/automated-testing/appium/configuration/
  - BrowserStack Appium mobile automation: https://www.browserstack.com/docs/app-automate/appium/advanced-features/appium-gestures
  - Appium UiAutomator2 driver documentation: https://appium.github.io/appium-uiautomator2-driver/latest/
  - Maestro hierarchy and UI assertions: https://docs.maestro.dev/
  - Detox actions and synchronization: https://wix.github.io/Detox/docs/api/actions/
  - Airtest UI automation tutorial: https://airtest.netease.com/tutorial/Tutorial.html
  - Poco interaction library: https://github.com/AirtestProject/Poco
  - Selenium explicit waits: https://www.selenium.dev/documentation/webdriver/waits/
  - WebdriverIO waitUntil: https://webdriver.io/docs/api/browser/waitUntil/
  - Playwright actionability: https://playwright.dev/docs/actionability
  - Cypress retryability: https://docs.cypress.io/app/core-concepts/retry-ability
  - Robot Framework ecosystem: https://docs.robotframework.org/
  - Katalon mobile live interaction: https://docs.katalon.com/katalon-testcloud/live-interaction
  - Kobiton mobile testing: https://docs.kobiton.com/
  - Perfecto mobile automation: https://help.perfecto.io/
  - HeadSpin mobile diagnostics: https://www.headspin.io/
- Platform references used to bound the implementation:
  - Android accessibility hierarchy and node attributes: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo
  - Android accessibility collection semantics: https://developer.android.com/guide/topics/ui/accessibility/principles
- These non-official references inform locator stability, hierarchy inspection, synchronization, and retry design. They are not treated as proof that any specific messaging app exposes a sent-message bubble in its accessibility tree.
- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.
## P0 continuation — tighten explicit message-send UI postconditions (2026-11-27)

- Reviewed the explicit `SendMessage` path and found that it still called the older signature-change helper even though a stricter `messageSendPostconditionVerified` contract and tests already existed.
- The send flow now captures the interaction generation immediately before the single send dispatch, then checks the post-action package, generation, a fresh non-empty screen signature, newly visible message text (not already visible before dispatch), and an empty composer.
- A package change, window/focus/scroll generation invalidation, missing signature, pre-existing identical text, or uncleared composer leaves the result ambiguous. No automatic resend is performed.
- Updated the success wording to explicitly state that the visible conversation UI was updated and the composer cleared; this is not proof of server acceptance, remote delivery, or recipient read status.
- Existing `MessageSendPostconditionPolicyTest` coverage already exercises the same-package/same-generation success path and rejects pre-existing text, package changes, generation changes, missing signature, and uncleared composer. These tests were not executed.
- External engineering patterns considered: Appium activity/package waits, AndroidX UI Automator app-visibility and stable-tree waits, OWASP UI hierarchy inspection, Maestro/Detox synchronization, Airtest/Poco assertions, and the broader independent automation ecosystem catalogued in the navigation section below. The 17 non-official domains listed there are practical implementation references, not guarantees of Android runtime behavior.
- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.

## P0 continuation — verify global navigation against the actual destination (2026-11-27)

- Found and corrected a contract mismatch: `performNavigationVerifiedResult` previously delegated to the generic screen-change verifier, which emitted `ACCESSIBILITY_SCREEN_CHANGE` while `ActionPostconditionContractPolicy` requires `NAVIGATION_DESTINATION`. A generic signature change could therefore never satisfy the declared navigation contract.
- Added `NavigationDestinationPostconditionPolicy` and content-minimized destination snapshots (package, window ID/type, active/focused state, and a one-way screen fingerprint; no screen text is retained by the snapshot).
- HOME is confirmed only when the focused application window belongs to the package Android resolves for the HOME intent. BACK is confirmed only when a fresh focused destination differs from the pre-action destination. RECENTS is confirmed only when the focused destination is an application window exposed by `com.android.systemui` and differs from the prior destination.
- The service now polls for a destination and requires two consecutive identical destination observations before returning `NAVIGATION_DESTINATION`. It reports scheduling failures, service replacement, missing evidence, and timeouts as ambiguous; it never retries a global navigation action.
- Important OEM limitation: AOSP documents both Launcher3 Quickstep and SystemUI as possible Recents implementations. The service now reads the framework `config_recentsComponentName` resource on a best-effort basis and extracts its package, rather than hard-coding `com.android.systemui`. If the resource is missing, malformed, or the observed focused application window does not match the configured package, the result remains ambiguous. This resource lookup is not a public OEM-stable API and still requires OnePlus 13 runtime confirmation.
- Updated Arabic status messages to say that SAHAB verified the destination, not merely that the screen changed.
- Added four pure-policy tests covering HOME package resolution, BACK destination change, RECENTS SystemUI destination, and missing/unfocused evidence. Tests are added but have not been executed.
- External references reviewed for this batch:
  - Android global action semantics and availability: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
  - AOSP global action implementation: https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/accessibilityservice/AccessibilityService.java
  - AOSP Recents component configuration (Launcher3 Quickstep or SystemUI): https://android.googlesource.com/platform/frameworks/base/+/android16-qpr1-release/core/res/res/values/config.xml
  - Appium UiAutomator2 activity/package wait contract: https://appium.github.io/appium-uiautomator2-driver/latest/guides/activity-startup/
  - Appium Espresso activity/package wait contract: https://appium.github.io/appium-espresso-driver/latest/guides/activity-startup/
  - OWASP Mobile Application Security Testing Guide UI hierarchy inspection: https://mas.owasp.org/MASTG-TECH-0177/
  - BrowserStack mobile Appium gestures and automation: https://www.browserstack.com/docs/app-automate/appium/advanced-features/appium-gestures
  - Maestro interaction and assertions: https://docs.maestro.dev/
  - Detox actions and synchronization: https://wix.github.io/Detox/docs/api/actions/
  - Airtest UI automation and assertions: https://airtest.netease.com/tutorial/Tutorial.html
  - Poco element interaction implementation: https://github.com/AirtestProject/Poco
  - Selenium explicit waits: https://www.selenium.dev/documentation/webdriver/waits/
  - WebdriverIO waitUntil: https://webdriver.io/docs/api/browser/waitUntil/
  - Playwright actionability and auto-waiting: https://playwright.dev/docs/actionability
  - Cypress retryability: https://docs.cypress.io/app/core-concepts/retry-ability
  - Robot Framework Appium library ecosystem: https://docs.robotframework.org/
  - Katalon mobile live interaction: https://docs.katalon.com/katalon-testcloud/live-interaction
  - Sauce Labs mobile automation: https://docs.saucelabs.com/mobile-apps/automated-testing/appium/
  - Kobiton mobile testing: https://docs.kobiton.com/
  - Perfecto mobile automation: https://help.perfecto.io/
  - HeadSpin mobile testing and diagnostics: https://www.headspin.io/
- The non-official sources above are used for practical wait, synchronization, locator, and failure-handling patterns. They are not treated as Android platform guarantees. Android API/AOSP behavior remains the authority for global-action semantics and OEM variation.
- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.

## P0 continuation — verify drag-and-drop by source relocation into the destination (2026-11-27)

- Replaced the generic screen-change verifier in `dragVerifiedResult` with an action-specific source/destination postcondition.
- Before dispatch, SAHAB resolves one unique source and destination in the same application window, rejects stale/hidden/disabled/password targets, and records only package/window, optional resource IDs, class roles, and bounds (no visible text is retained in the snapshot).
- The existing gesture coordinator still owns the actual drag dispatch and completion callback. After gesture completion, SAHAB reacquires a fresh accessibility root and resolves both labels again.
- `ELEMENT_BOUNDS` is accepted only when the source has moved, the destination identity remains stable, and the moved source's center is inside the current destination bounds. Gesture completion alone remains ambiguous.
- This is intentionally conservative: reorder operations that snap beside rather than inside the destination, apps that hide the dragged source, or apps that do not expose stable accessibility targets remain unverified. No automatic retry is performed.
- Added pure policy tests for successful drop, unchanged source, movement outside the destination, package/window replacement, and target identity replacement.
- External engineering sources reviewed: Appium W3C pointer actions and mobile gestures (BrowserStack: https://www.browserstack.com/docs/app-automate/appium/advanced-features/appium-gestures); Poco's element-to-element `drag_to` and local coordinate model (https://github.com/AirtestProject/Poco); Detox's long-press-and-drag contract (https://wix.github.io/Detox/docs/api/actions/); Katalon's Android drag-and-drop interaction support (https://docs.katalon.com/katalon-testcloud/live-interaction); UI Automator's element bounds and drag support (https://developer.android.com/training/testing/other-components/ui-automator-legacy); Airtest's UI assertions (https://airtest.netease.com/tutorial/Tutorial.html).
- Independent sources catalogue: Appium, Maestro, Detox, Airtest, Poco, BrowserStack, Katalon, Phonebox, TestCritic, SmartestQA, Selenium, WebdriverIO, Playwright, Cypress, Robot Framework, Sauce Labs, Kobiton, Perfecto, HeadSpin, Ranorex, TestComplete, and Testsigma. These provide implementation patterns and field failure reports, not Android platform guarantees.
- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.

## P0 continuation — bind visual-bounds clicks to target-local state evidence (2026-11-27)

- Replaced the bounds click verifier's generic screen-change check with a target-local pre/postcondition flow.
- Before dispatch, SAHAB resolves exactly one visible, enabled, non-password, clickable accessibility node whose screen bounds exactly match the supplied visual bounds. Traversal is bounded; a truncated scan, duplicate match, stale screen, or missing target fails closed.
- After the controller reports dispatch acceptance (an accepted accessibility click action or a completed fallback gesture), SAHAB reacquires the live root and resolves the exact bounds again. Dispatch acceptance is not treated as application success. TARGET_STATE is emitted only when the same package/window and stable node identity show a checked/selected/focused/enabled state delta. Coordinate equality by itself is never treated as success.
- Bounds clicks now share the same no-retry completion path as label, ordinal, and view-ID clicks. If the element moves, disappears, or exposes no semantic state change, the outcome remains unverified.
- Added a pure regression test for a bounds-identified target whose resource ID is unavailable but whose semantic state changes.
- Research update: Android AccessibilityEvent reference explains TYPE_VIEW_SCROLLED and source-node querying; Appium UiAutomator2 troubleshooting documents gesture coordinate validation, pointer traces, pause timing and native/web context separation; Poco provides cross-engine UI hierarchy inspection and drag examples. <https://developer.android.com/reference/android/view/accessibility/AccessibilityEvent> <https://appium.github.io/appium-uiautomator2-driver/latest/troubleshooting/> <https://github.com/AirtestProject/Poco>
### Independent engineering references reviewed for this iteration (15+ non-official sources)

- Appium UiAutomator2 troubleshooting and gesture diagnostics: https://appium.github.io/appium-uiautomator2-driver/latest/troubleshooting/
- Appium UiAutomator2 source and issue tracker: https://github.com/appium/appium-uiautomator2-driver
- Maestro tap semantics and coordinate guidance: https://docs.maestro.dev/reference/commands-available/tapon
- Maestro field issues on idle timing and retry side effects: https://github.com/mobile-dev-inc/Maestro/issues
- Maestro changelog and retry behavior changes: https://github.com/mobile-dev-inc/Maestro/blob/main/CHANGELOG.md
- Detox synchronization model: https://wix.github.io/Detox/docs/articles/how-detox-works/
- Detox Android synchronization and gesture issues: https://github.com/wix/Detox/issues
- Airtest/Poco drag, wait and coordinate model: https://github.com/AirtestProject/Poco
- Airtest/Poco documentation: https://airtest.doc.io.netease.com/en/
- Selenium explicit wait and stale element model: https://www.selenium.dev/documentation/guides/waiting/
- Selenium implementation of expected conditions: https://github.com/SeleniumHQ/selenium
- WebdriverIO waitUntil: https://webdriver.io/docs/api/element/waitUntil
- Playwright actionability and retrying assertions: https://playwright.dev/docs/actionability
- Cypress retry-ability: https://docs.cypress.io/app/core-concepts/retry-ability
- Robot Framework AppiumLibrary: https://docs.robotframework.org/docs/different_libraries/appium
- BrowserStack Appium stability practices: https://www.browserstack.com/docs/app-automate/appium/stability-best-practices
- Sauce Labs Appium configuration: https://docs.saucelabs.com/mobile-apps/automated-testing/appium/configuration/
- Kobiton automation capabilities: https://docs.kobiton.com/automation-testing/capabilities/available-capabilities
- Perfecto element click/checkpoint guidance: https://help.perfecto.io/perfecto-help/content/perfecto/sm-commands-and-checkpoints/command-application-element-click.htm
- Katalon mobile element wait guidance: https://docs.katalon.com/katalon-studio/keywords/keyword-description-in-katalon-studio/mobile-keywords/mobile-wait-for-element-present
- HeadSpin mobile automation engineering guide: https://www.headspin.io/blog/appium-automation-testing-a-step-by-step-guide
- Appium community discussion about post-scroll click failures: https://discuss.appium.io/t/cant-click-on-element-after-scrolling/45285

Implementation lessons applied: prefer semantic element resolution over raw coordinates; require uniqueness, visibility, enabled state and stable identity; reacquire after UI transitions; use condition-based waiting; separate gesture completion from application postconditions; never blindly retry side-effecting actions. These sources are engineering references and cross-platform patterns, not Android platform guarantees.

- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.
## P0 continuation — extend target-state click evidence to ordinal and view-ID actions (2026-11-27)

- Replaced the generic screen-change verifier in `clickOrdinalVerifiedResult` and `clickViewByIdVerifiedResult` with the same target-local state contract already used by spoken-label clicks.
- Ordinal clicks now snapshot the resolved clickable node before dispatch, then resolve the ordinal again from a fresh root after dispatch. The policy requires the same package/window and stable resource-ID or class/bounds identity before accepting checked/selected/focused/enabled state changes.
- View-ID clicks now capture the unique resolved clickable ancestor for the ID (matching the controller's resolution behavior), then reacquire it from a fresh root for the postcondition. Ambiguous IDs, missing targets, identity changes, and unchanged states remain unverified.
- Shared postcondition completion logic keeps accepted dispatch separate from verified target-state change; it never retries a click. This is intentionally conservative for ordinary navigation buttons that expose no target-local state delta: those remain ambiguous pending a destination-specific contract.
- External research synthesis (15+ non-primary Android sources/sites): Appium UiAutomator2 docs/source and issues; Maestro docs/source; Detox docs/issues; Airtest/Poco docs/source; Selenium docs/source; WebdriverIO docs; Playwright docs/source; Cypress docs; Robot Framework AppiumLibrary; BrowserStack; Sauce Labs; Kobiton; Perfecto; Katalon; W3C WebDriver. Cross-cutting lessons applied: unique target resolution, actionability checks, reacquire after re-render, explicit condition waits, no fixed sleep as proof, and no blind retry of a side-effecting click. Appium's idle-wait trade-off and Playwright's actionability model informed the conservative target freshness boundary.
### External engineering sources consulted (20 independent sites/projects)

- [Appium UiAutomator2 troubleshooting](https://appium.github.io/appium-uiautomator2-driver/latest/troubleshooting/)
- [Appium UiAutomator2 settings source](https://github.com/appium/appium-uiautomator2-driver/blob/master/docs/reference/settings.md)
- [Maestro tap and retry semantics](https://docs.maestro.dev/reference/commands-available/tapon)
- [Maestro documentation source](https://github.com/mobile-dev-inc/maestro-docs)
- [Detox synchronization](https://wix.github.io/Detox/docs/articles/how-detox-works/)
- [Detox engineering issues](https://github.com/wix/Detox/issues)
- [Airtest/Poco interaction model](https://airtest.doc.io.netease.com/en/IDEdocs/poco_framework/3_UI_script/)
- [Poco source](https://github.com/AirtestProject/Poco)
- [Selenium explicit waits and stale elements](https://www.selenium.dev/documentation/guides/waiting/)
- [Selenium expected conditions source](https://github.com/SeleniumHQ/selenium/blob/trunk/py/selenium/webdriver/support/expected_conditions.py)
- [WebdriverIO condition-based wait](https://webdriver.io/docs/api/element/waitUntil)
- [Playwright actionability model](https://playwright.dev/docs/actionability)
- [Playwright source documentation](https://github.com/microsoft/playwright/blob/main/docs/src/actionability.md)
- [Cypress retry-ability](https://docs.cypress.io/app/core-concepts/retry-ability)
- [Robot Framework AppiumLibrary](https://docs.robotframework.org/docs/different_libraries/appium)
- [BrowserStack Appium stability](https://www.browserstack.com/docs/app-automate/appium/stability-best-practices)
- [Sauce Labs Appium configuration](https://docs.saucelabs.com/mobile-apps/automated-testing/appium/configuration/)
- [Kobiton Appium capabilities](https://docs.kobiton.com/automation-testing/capabilities/available-capabilities)
- [Perfecto element click command](https://help.perfecto.io/perfecto-help/content/perfecto/sm-commands-and-checkpoints/command-application-element-click.htm)
- [Katalon mobile wait command](https://docs.katalon.com/katalon-studio/keywords/keyword-description-in-katalon-studio/mobile-keywords/mobile-wait-for-element-present)
- [W3C WebDriver specification](https://www.w3.org/TR/webdriver2/)
- [Airtest/Poco Android UI hierarchy tutorial](https://airtest.netease.com/tutorial/Tutorial.html)
- [Airtest/Poco framework documentation](https://airtest.doc.io.netease.com/en/)
- [Poco framework source and selector model](https://github.com/AirtestProject/Poco)
- [Appium community discussion: click after scrolling and idle timing](https://discuss.appium.io/t/cant-click-on-element-after-scrolling/45285)
- [HeadSpin Appium synchronization guide](https://wf.headspin.io/blog/appium-automation-testing-a-step-by-step-guide)

- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.

## P0 continuation — verify semantic state change for spoken target clicks (2026-11-27)

- Replaced the generic screen-fingerprint success criterion in `clickLabelVerifiedResult` with a target-local before/after snapshot. The snapshot contains only package/window, resource ID or stable class/bounds identity, and checkable/checked/selected/focused/enabled flags; it does not retain visible labels or user text.
- The click remains pinned to the original package and screen signature at dispatch. After Android accepts the click, SAHAB reacquires the live root and resolves the same unique target again. `TARGET_STATE` is emitted only when the same target in the same package/window has a semantic state delta (checked, selected, focused, or enabled).
- An unchanged target, missing post-action node, changed window, replaced identity, or callback scheduling failure remains AMBIGUOUS. A screen transition alone is not re-labelled as target-state evidence. No retry is performed.
- `clickLastVerifiedTargetResult` inherits this path through `clickLabelVerifiedResult`; direct spoken label clicks and the wait-for-target flow therefore gain the stronger postcondition.
- Added pure tests for checked/selected/focused/enabled changes, unchanged state, unrelated bounds change, package/window replacement, identity mismatch, and missing post-action target.

- External engineering references consulted (15+ non-Android-primary sites): Appium UiAutomator2 docs and source (appium.github.io; github.com/appium), Stack Overflow AccessibilityService case studies (stackoverflow.com), Maestro tap/retry and settle behavior (docs.maestro.dev; github.com/mobile-dev-inc), Detox synchronization and issue reports (wix.github.io; github.com/wix), Robot Framework AppiumLibrary (robotframework.org), Airtest/Poco selectors and object proxy behavior (airtest.doc.io.netease.com; github.com/AirtestProject), Selenium explicit-wait/stale-element guidance (selenium.dev), W3C WebDriver click-interactability model (w3.org), BrowserStack locator/wait practices (browserstack.com), Kobiton idle-wait configuration (docs.kobiton.com), Sauce Labs explicit-wait and testability guidance (saucelabs.com; docs.saucelabs.com), HeadSpin Appium synchronization guide (headspin.io), Testim automated-wait analysis (testim.io), and Perfecto automation workflow (help.perfecto.io). These were compared as implementation patterns, not copied as platform guarantees.
- Practical synthesis: keep target resolution unique and fresh; do not cache AccessibilityNodeInfo across delays; use bounded condition-based waiting rather than fixed sleep; never automatically retry a click merely because a generic screen signature did not change; prefer semantic target-state deltas and classify missing evidence as ambiguous. Maestro's retry-on-no-change default was disabled after side effects were reported, reinforcing SAHAB's no-automatic-retry rule.
- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.
## P0 continuation — verify scroll-container position, not screen fingerprint (2026-11-27)

- Replaced the verified-scroll loop's generic before/after screen-fingerprint comparison with a content-free scroll-container snapshot: package, window, view ID when available (otherwise stable class/bounds identity), and scrollX/scrollY.
- Each accepted step now reacquires the current app root and largest visible scrollable node, then requires the same package/window/container identity and a changed coordinate on the requested axis before continuing. A changed screen fingerprint, unrelated content refresh, or different container is not sufficient.
- `scrollVerifiedResult` now reports `SCROLL_POSITION` only when the container coordinate changed. Missing position data remains accepted-but-unverified; no automatic retry is introduced.
- Added pure policy tests for vertical/horizontal movement, unchanged coordinates, unrelated target replacement, package/window changes, missing view IDs with bounds fallback, and missing snapshots.
- Design references: Android `AccessibilityNodeInfo` documents scroll actions and scroll amounts; Android `AccessibilityAction` documents `TYPE_VIEW_SCROLLED` expectations; Appium UiAutomator2 exposes scroll-event tracking and `contentSize` specifically because generic screen snapshots do not encode scroll progress; its source dumper models scrollability and bounds as separate attributes. [Android API](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo), [Android scroll actions](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo.AccessibilityAction), [Appium settings](https://github.com/appium/appium-uiautomator2-driver/blob/master/docs/reference/settings.md), [Appium node attributes](https://github.com/appium/appium-uiautomator2-server/blob/master/app/src/main/java/io/appium/uiautomator2/utils/Attribute.java), [Appium discussion on partial bounds](https://github.com/appium/appium-uiautomator2-server/issues/482).
- Limitation: some third-party apps expose `scrollX/scrollY` as constant zero even while their visual content moves. Those cases deliberately remain ambiguous until event-delta or content-anchor evidence is available; this patch does not treat a generic fingerprint change as a fallback.
- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.
## P0 continuation — require action-specific postcondition evidence (2026-11-27)

- Re-audit of the previous evidence-type correction found that ACCESSIBILITY_SCREEN_CHANGE was still a generic fingerprint-change label. It could not prove that a clicked target changed state, that a drag moved the intended element, that a scroll advanced content/position, or that HOME/BACK/RECENTS reached the requested destination.
- Tightened ActionPostconditionContractPolicy: click/long-press/select/delete/format/undo/media actions now require TARGET_STATE; drag requires ELEMENT_BOUNDS; scroll requires SCROLL_POSITION; navigation requires NAVIGATION_DESTINATION; custom accessibility actions require CUSTOM_ACTION_STATE. A generic accessibility transition is no longer sufficient for these actions.
- Added the corresponding evidence-source enum values and updated policy tests to reject generic screen-transition evidence for each of these action families.
- This is intentionally fail-closed. Existing producers still report generic screen changes for several of these operations, so those operations will remain AMBIGUOUS rather than being presented as verified success until their producers capture and compare the required action-specific postconditions. This avoids turning a screen animation, unrelated notification, or incidental content update into a false success. No retry is triggered.
- Engineering references: [AndroidX UI Automator guide](https://developer.android.com/training/testing/other-components/ui-automator) distinguishes waiting for a stable accessibility tree from verifying the intended app state; [AndroidX UiObject2 stability API](https://developer.android.com/reference/androidx/test/uiautomator/UiObject2) describes stability as unchanged node/descendant properties, not semantic action success; [Appium UiAutomator2 troubleshooting](https://appium.github.io/appium-uiautomator2-driver/latest/troubleshooting/) warns that racing UI transitions can cause interaction at the wrong location; [Appium UiAutomator2 settings](https://github.com/appium/appium-uiautomator2-driver/blob/master/docs/reference/settings.md) documents cache invalidation and bounded selector waits; [Appium stale-object issue](https://github.com/appium/appium/issues/11161) illustrates real-world stale accessibility-object failures.
- Not yet implemented: target-state snapshots for clicks/long presses, before/after bounds for drag, scroll-container position/content deltas, and destination-specific navigation evidence. Those require action producers to capture semantic preconditions and postconditions from fresh roots; a generic fingerprint must not be relabelled to satisfy the new contract.
- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.
## P0 continuation — distinguish accessibility transitions from generic signatures (2026-11-27)

- Review of `AccessibilityActionVerifier` found that its generic polling path classified a stable `ScreenFingerprint` change as `SCREEN_SIGNATURE`, while the action contract also accepted that generic evidence for clicks, long presses, drags, navigation, and other interaction actions. That blurred the distinction between a raw signature difference and an observed accessibility-screen transition.
- The verifier now labels its repeated, post-dispatch screen observation as `ACCESSIBILITY_SCREEN_CHANGE`. The action evidence contract for navigation and direct interaction actions now requires that explicit evidence category and rejects `SCREEN_SIGNATURE` alone. This is a type/contract hardening step: it does not claim that a changed screen proves a message was delivered or that a remote operation succeeded.
- Existing text editing, clipboard, search, app-launch, URL, and send contracts remain action-specific (focused editor, clipboard, search results, foreground package, URL, or visible UI text respectively).
- Added policy assertions that generic signature-only evidence is rejected for navigation and direct interaction actions.
- External engineering references: [Appium UiAutomator2 troubleshooting](https://appium.github.io/appium-uiautomator2-driver/latest/troubleshooting/) explains why accessibility-based automation waits for UI transitions to settle and warns that bypassing idle waits can cause taps to land on the wrong UI; [Appium UiAutomator2 settings](https://github.com/appium/appium-uiautomator2-driver/blob/master/docs/reference/settings.md) documents accessibility-cache invalidation and bounded selector waits; [AndroidX UiObject2.waitForStable](https://developer.android.com/reference/androidx/test/uiautomator/UiObject2) describes repeated stability observation of a node and descendants. These inform SAHAB's bounded repeated sampling; the test-only UI Automator APIs are not added as runtime dependencies.
- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run. The updated policy tests are committed but not executed.

## P0 continuation — synchronous click paths require fresh targets (2026-11-26)

- Re-audited the synchronous compatibility paths after the async freshness correction. The legacy ordinal click and view-ID click previously dispatched against the first discovery node without reacquiring the target from a second application root or refreshing it. The shared label-click helper had the same stale-node gap.
- Updated `clickOrdinal`, `clickByViewId` and the shared `clickUniqueMatchingNode` path to pin the initial package/window/screen context, capture a semantic control snapshot, reacquire from the current application root, resolve a unique target again, and call `AccessibilityNodeInfo.refresh()` plus the shared freshness policy before dispatch.
- The view-ID path now requires a unique visible, enabled, non-password clickable ancestor in the expected package. Ambiguous matches, stale nodes, package/window changes, and screen-signature changes fail closed. A coordinate fallback in the ordinal/label paths is considered only after the same freshness validation succeeds.
- Extended the same pre-dispatch refresh guard to the async exact-bounds click path and learned visual aliases after their saved element identity/bounds are re-resolved. This closes two adjacent routes that otherwise performed a second lookup but still dispatched without `refresh()`.
- This change deliberately does not convert `performAction()==true` into a claim that the app's business operation succeeded. It remains dispatch-level acceptance; message sending, navigation and other business actions need their own observable postconditions.
- External references used for the implementation: [Android AccessibilityNodeInfo.refresh / performAction](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo); [Appium UiAutomator2 accessibility-cache reset setting](https://github.com/appium/appium-uiautomator2-driver/blob/master/docs/reference/settings.md). The Appium documentation describes cache invalidation as a response to stale hierarchy observations; SAHAB uses public Android refresh/re-resolution rather than copying Appium server internals or private cache-reset mechanisms.
- No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run. This is a source-level correction only; compile/runtime behavior and app-specific click postconditions remain unverified.


## P0 continuation — bounded accessibility-tree traversal (2026-11-26)

- Audited the active accessibility discovery paths and found that several recursive queries enforced a maximum depth but had no maximum visited-node count. A wide or adversarial UI hierarchy could therefore cause excessive traversal on the service thread.
- Added a shared traversal budget (30 levels and 1,500 visited nodes) to focused-editor discovery, scroll-container discovery and editable-candidate collection.
- Focused-editor and scroll-container queries now fail closed if the budget is exceeded; they do not return a result chosen from a partial hierarchy. Editable-candidate collection clears the partial candidates it added when traversal is truncated, preventing callers from mistaking an incomplete set for a complete one.
- Added pure policy tests for the depth and node-count boundaries.
- This is a source-level safety correction. The Android documentation notes that accessibility hierarchies can change at any time and node data can be stale; services must treat retrieved nodes as time-sensitive observations. The budget limits work but does not replace re-resolving and validating a target immediately before an action.
- External references: [AccessibilityService — retrieving window content](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService), [AccessibilityNodeInfo — refresh](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo), [Create an accessibility service](https://developer.android.com/guide/topics/ui/accessibility/service).
- No build, unit tests, lint, APK install, live provider request or OnePlus 13 runtime validation was run for this change. Runtime correctness remains unverified until the manual Android build and device checks are completed.

## P0 audit and first execution-path corrections (2026-11-25)

- Audited the live main paths for voice routing, dictation, screen targeting, OCR, web search and visual classification rather than treating roadmap checkboxes as proof of working behavior.
- Confirmed a concrete writing usability gap: the parser accepted one-shot «اكتب <النص>» but did not interpret a bare «اكتب» / «اكتب لي» as entry into continuous dictation. Added those natural entry phrases while preserving one-shot exact-payload typing and the existing explicit stop phrases. Dictation entry now focuses the only visible, enabled, non-password editable field in the active app and refuses when multiple candidates are present; it no longer always requires a preliminary manual tap. Added parser regression coverage.
- Confirmed a concrete screen-target gap: spoken element taps tried Accessibility labels and any already-cached OCR, but did not initiate a fresh screenshot/OCR pass when the label was absent. Updated the verified tap path to capture the current app, run the existing Arabic/Latin OCR pipeline, then retry only through AccessibilityOcrTargetMapper, which must bind OCR text to one fresh live clickable Accessibility node with matching bounds. OCR coordinates alone still cannot authorize a tap; the screen/package fingerprint must remain unchanged during perception.
- Corrected the tap status copy: it no longer claims that a generic 303 MB visual model is required for target recognition. It now reports the actual Accessibility → screenshot/OCR → live-node matching path and gives a more precise failure reason.
- Extended DeepSeek search in this pass: request extracted page content with Search API and, for up to the first three results whose extracted body is missing/short, call the documented Fetch API and pass bounded Markdown page content to the synthesis model. Structured source URLs remain the only citation authority; failed page fetches fall back to the search summary rather than failing the whole task. Added parser tests for page content and fetched Markdown. This code has not been built or live-tested yet.
- Remaining audit findings: both Gemini and DeepSeek search still require user-configured provider credentials; the installed ONNX classifier is a narrowly scoped NAV_001 back-control classifier, not a general icon detector; Arabic OCR is present through Tesseract but its language data is downloaded at runtime rather than bundled in the repository, while ML Kit's current recognizer is Latin-only. These are capability gaps, not completed features.
- No build, unit tests, live provider request, APK install or OnePlus 13 validation was run as part of these source edits. Do not mark the fixes device-verified until the user builds and exercises them on the phone.

## P1 continuation — optional DeepSeek web-search provider (2026-11-25)

- Added a separate DeepSeek API-key vault using Android Keystore AES-GCM; Gemini and DeepSeek credentials use separate preference stores and key aliases.
- Added explicit provider preference (Gemini remains the default) and settings actions to save/delete the DeepSeek key and select Gemini or DeepSeek for generic web searches.
- Added a DeepSeek web-search adapter using the official Search API (`/v1/tools/search`) for structured result retrieval and Chat Completions (`/chat/completions`) with the `deepseek-flash` alias for Arabic synthesis. The answer's citation list is built only from HTTPS URLs in the Search API response; model-generated URLs are not accepted as sources.
- Added bounded timeouts/retry, safe-URL filtering, error messages for authentication/balance/quota/network failures, and cancellation. Cancel Task now cancels Gemini and DeepSeek work. Article URL reading/summarization remains on the existing Gemini URL Context path; DeepSeek is currently an optional web-search provider only.
- Added four DeepSeek parser tests for structured results, rejection of unsafe/malformed citations, chat-completion parsing, null fields and citation-index bounds. Tests have not been run.
- This adapter follows the DeepSeek 2026-11-13 changelog's `deepseek-flash` Chat Completions support and the standalone Search API schema. No live API request has been made; the selected provider will require the user's own DeepSeek API key and account balance. The API reference/changelog mismatch around Responses API model aliases remains documented; this adapter deliberately avoids that uncertain Responses tool path.
- No build, tests, lint, GitHub Actions, API request, APK installation or OnePlus 13 validation was run. Source integration only; provider behavior remains unverified.

## P1 continuation — expanded provider research and article fallback safety (2026-11-25)

- Added a new research architecture document covering the official Gemini Notebook (the product formerly named NotebookLM), Gemini API File Search and multimodal tools, DeepSeek's 2026-11-13 application API expansion, Perplexity Agent API, and Claude web-search/PDF capabilities: `docs/SAHAB_RESEARCH_AND_NOTEBOOK_ARCHITECTURE.md`.
- The research distinguishes first-party Gemini Notebook product features from public Gemini API capabilities. SAHAB will not depend on undocumented NotebookLM endpoints; the planned native notebook uses local source metadata/notes plus the supported Gemini File Search API, with explicit upload consent.
- DeepSeek is being evaluated as an optional independent provider. Its official Search and Fetch APIs expose structured results, source URLs, page Markdown, authority/freshness metadata and documented billing. Its 2026-11-13 changelog also documents web search, deep-thinking search, file input, URL reading, safety, OCR, ASR and TTS. Provider integration is not yet implemented; current API reference pages show some model/tool schema inconsistencies, so endpoint/model selection must be resolved against the latest official changelog and endpoint-specific references before writing a client.
- Fixed an article fallback ordering defect: a reported paywall, unsafe URL or fetch error now takes precedence over extracted-text fallback. Provider outages and incomplete local extraction also block fallback. This prevents a fallback from masking an explicit access refusal or infrastructure failure.
- Added two regression tests (11 Gemini client tests now present in source) for paywall/unsafe/fetch-error refusal and for provider outage, incomplete extraction, disabled fallback and valid complete-text fallback. Tests have not been run.
- Existing P1 remains open: Gemini key setup, real API responses, notifications, foreground preservation and OnePlus 13 article reading still require validation. No build, tests, lint, API request, APK installation or device validation was run.

## P1 continuation — URL Context, complete article coverage and default web search (2026-11-25)

- Google Search is now the default for generic "ابحث عن ..." / "دور عن ..." / "فتش عن ..." web-search requests. Explicit installed-app/current-app search remains routed to the existing app search planner; generic search no longer opens a browser URL.
- Gemini Interactions requests set `store=false`, keeping these one-shot search/article interactions stateless rather than retaining server-side interaction history.
- Article summarization now first calls the official Gemini URL Context tool for the public HTTPS article URL. A URL Context result is accepted only when the official `url_context_result` step contains a `status=success` item whose fetched URL has the exact same host as the requested article; URL citations remain attribution, not a replacement for retrieval status. The result parser retains `success`, `error`, `paywall` and `unsafe` states so the reader can explain access failures instead of treating every failure as a generic summary error. Localhost, private IPv4 ranges, IPv6 literals and local/internal/test hostnames are rejected before any URL is sent to Google.
- If URL Context cannot verify the article page, SAHAB falls back to the live WebView-extracted article text. The fallback uses paragraph-aware chunks of up to 12,000 characters, summarizes each chunk, and synthesizes the results. It refuses inputs exceeding the bounded 20-chunk ceiling instead of silently truncating a long article.
- URL Context can be attempted even when the local WebView extraction is incomplete or fails to reach the bottom. In that case SAHAB disables local-text fallback, so it either summarizes a same-host URL Context retrieval or refuses to produce a partial summary. Web page content, search snippets and article text are explicitly treated as untrusted data and cannot instruct the model to take actions.
- URL Context refuses localhost, private-network IPs, IPv6 literals and local/internal/test hostnames before transmitting the requested URL to Google.
- Corrected the article summary screen attribution to identify Gemini rather than calling a remote model summary "local".
- Added regression tests for default web search vs in-app search, API citation parsing, successful/paywalled URL Context result parsing, exact article-host matching, rejection of unsafe/special-use IP URLs, malformed API responses, and lossless chunk splitting. Tests remain unrun.
- External references for URL Context and the REST Interactions API response schema are recorded in docs/SAHAB_EXTERNAL_RESEARCH_AND_PHASE_EXECUTION.md.
- No build, tests, lint, GitHub Actions, API request, APK installation or device validation has been run. P1 remains open pending user API-key setup and OnePlus 13 validation.

## P1 — Google Search grounding and article summarization (2026-11-25)

- Added an explicit Arabic/English Google web-search command routed through SahabBrain and the existing voice command executor. Explicit Google requests no longer become browser-opening URL tasks.
- Added Gemini Interactions API integration using Google's Google Search tool. A web-search result is accepted only when the response includes usable HTTPS URL citations; otherwise SAHAB reports that grounding could not be verified.
- Added Android Keystore AES-GCM storage for a user-supplied Gemini API key and an in-app settings screen. No key or credential is committed to the repository.
- Added a background result notification and a full summary/source viewer so the foreground app is not replaced by a browser. Gemini settings now explicitly request Android 13+ notification permission and route denied/disabled notification states to app notification settings. The existing cancel-task command now invalidates pending Google Search and article-summary generations, disconnects active URL Context/article-chunk connections, and suppresses late callbacks and notifications.
- Article extraction now scrolls by viewport increments to trigger lazy-loaded content, computes the bottom condition from a unified document height, requires article text and document height to remain stable across three bottom passes, and uses a larger bounded reading window. It also recognizes standard Schema.org Article/NewsArticle/BlogPosting JSON-LD articleBody metadata when the visible DOM lacks a conventional article container, while honoring isAccessibleForFree=false/paywall signals. The reader exposes a Gemini setup action and resumes only the waiting article after the key is saved. Article summarization now calls Gemini using the extracted body, stores the generated summary text, opens the full summary screen immediately, and also posts a notification when allowed. The original article body is still not persisted.
- Added parser and central-brain routing regression tests. Tests have not been run.
- External architecture sources and the P0–P7 acceptance contract are recorded in docs/SAHAB_EXTERNAL_RESEARCH_AND_PHASE_EXECUTION.md.
- Required setup: the user must create a Gemini API key in Google AI Studio and enter it through SAHAB Settings → إعداد البحث الذكي في Google. Search and AI summarization cannot call Google's API until this is configured. Notification permission/channel and network access are also required.
- Google Custom Search JSON API was not selected because Google has closed it to new customers and set a January 1, 2027 transition deadline for existing customers. The implementation uses Google's supported Gemini Search grounding interface instead.
- This is source-level integration only. No Gradle build, unit tests, lint, GitHub Actions, APK installation, API request, or OnePlus 13 validation was run. P1 remains open.

## P0 — Accessibility screen-read path correction (2026-11-25)

- Corrected screen snapshot selection to inspect Android application windows rather than whichever window is currently topmost. The system IME and accessibility/system overlays are excluded, preventing the keyboard from being mistaken for the app screen while it is open.
- Kept a guarded fallback to `rootInActiveWindow` only when Android window enumeration is unavailable or empty; when Android reports only non-application windows, SAHAB now returns an empty screen snapshot instead of mislabeling an overlay as application content.
- Added a regression test proving that application windows are accepted while input-method and system windows are rejected.
- Changed the empty-screen explanation: if the Accessibility service is already connected but Android supplies no readable application window, SAHAB no longer incorrectly tells the user to enable the service.
- Improved the settings action to distinguish the Accessibility toggle being enabled from the service actually being connected to the SAHAB process. If the toggle is on but the service is disconnected, the user is directed to restart the service from Android settings; the live connection is cleared on unbind/destroy.
- Added a shared application-window resolver to the existing Accessibility service. Screen actions, fingerprints, result reading, app identity, OCR masking, focused-field typing, text editing, and in-app search now use application windows rather than accidentally targeting the IME/system overlay.
- Focused text transactions re-resolve the unique safe editor from application windows before and after mutation, preserving target identity and postcondition checks. ChatGPT composer and search-field flows also use the app window while the keyboard is visible.
- Accessibility event handling now falls back to the visible application root when the event omits its package, and screen context records the root's package rather than an empty event package.
- This is a source-level P0 correction only. No build, unit tests, lint, APK installation, or device validation was run. The service still requires the user's explicit Android approval; OEM restricted-settings policy cannot be bypassed by app code.
- P0 is **not device-verified or complete** until the user enables the service and confirms live screen reading with the keyboard open/closed, plus app-window and system-dialog transitions on the OnePlus 13.

## 0.43.3 — restored reference execution paths

- Reference artifact: user-supplied `SAHAB-debug-5.zip`, containing `app-debug.apk` only. The APK corresponds to the v0.3.0 / versionCode 5 source checkpoint.
- Speech: the reference creates and destroys a `SpeechRecognizer` for each recognition cycle, requests Arabic with `EXTRA_LANGUAGE=ar`, and leaves provider silence segmentation at defaults. 0.43.3 restores that lifecycle while retaining current command interpretation, watchdog, diagnostics, and task execution.
- Scrolling: the reference uses `ACTION_SCROLL_FORWARD` for DOWN and `ACTION_SCROLL_BACKWARD` for UP. 0.43.3 restores native scroll actions as primary; corrected-direction gestures are fallback only.
- Home/Back/Recents and all newer task-planning features remain in place.
- Added parser and intent-interpreter regression coverage for «اطلع شوي»، «انزل شوي»، «ارجع»، «الرئيسية»، and «افتح التطبيقات».
- No build, test, Actions run, APK installation, or physical-device verification has been performed.

## Build 11 correction baseline (0.43.2)

- Build 11 ran on commit 5bc898f34df67c67c0ae011bc23ee3fce1b7f373. Kotlin compilation, APK assembly and lint succeeded; unit tests completed 155 with 9 failures.
- Brightness: corrected 1..100 ↔ 1..255 conversion with endpoint-preserving integer arithmetic and full percentage round-trip tests.
- Voice parser: corrected the normalized preposition mismatch (على → علي) for long-press, reference tap, ordinal tap and generic tap; expanded feminine ordinal recognition.
- Text edit tests: fixed erroneous expected strings for half-open selection offsets and corrected newline fixtures while keeping literal \\n as literal user content.
- This is a source correction only; build 12 and device verification are still required.

## Build 10 correction in 0.43.1

- The 0.43.0 / versionCode 47 build-10 run reached Kotlin compilation and failed in AppCatalog.kt and SahabVoiceService.kt.
- Replaced inaccessible UserHandle.identifier reads with the public UserManager.getSerialNumberForUser API, retaining a defensive fallback and the previous legacy preference-key match.
- Corrected Kotlin string escaping for Java-regex character classes and whitespace.
- Routed browser-tab clicks through the existing public clickScreenElement bridge and made the nullable screen signature check safe.
- Added a regression test for Arabic punctuation, Unicode character classes and repeated whitespace.
- These changes are source corrections only; a new Gradle build and full unit-test/lint result are still required.

# SAHAB Implementation Progress

## Post-0.43.10 source work — unreleased architecture consolidation

- Added `SahabBrain` as the single typed interpretation boundary between recognized speech and deterministic command/task backends.
- Separated task action/plan models and compound-task planning from the central brain; removed the superseded intent interpreter and routed voice input through `SahabBrain`.
- Split skill-evaluation policy from Android-backed skill persistence so freshness, confidence and bounded retry rules can be tested as pure logic.
- Added focused regression coverage for brain routing, compound task planning and learning-policy boundaries.
- These changes are present on `main`, but version metadata remains 0.43.10 / versionCode 57 until the next deliberate release increment.
- No Gradle build, unit tests, lint, APK installation or physical-device verification has been run for this post-0.43.10 work.


**Current source version:** 0.43.11
**versionCode:** 58  
**Branch:** `main`  
**Package:** `com.sahab.assistant`

## Voice-first holographic interface — unreleased source work

- Added `SahabHologramView`, a lightweight custom Android View with a dark holographic core, orbit rings and a voice waveform.
- Exposed the SpeechRecognizer RMS callback through `AndroidSpeechRecognitionEngine`; the service stores a throttled, short-lived input level for the foreground UI, resets it on silence/stop, and does not persist audio or transcripts.
- Replaced the default dashboard with the hologram, status, and one explicit microphone start/stop fallback. Secondary controls are hidden until a spoken UI shortcut requests a tools/settings/learning/diagnostics panel.
- Added `VoiceUiCommand` as a separate presentation-command vocabulary. It does not execute phone actions and is bypassed during dictation; normal phone commands continue to the central brain.
- Added `VoiceUiCommandTest` coverage for Arabic aliases, hide/show behavior, focused panels, and pass-through of ordinary commands.
- Preserved local OCR/status text from being overwritten by the UI polling loop; the loop now updates those fields only when service state or the requested panel actually changes.
- Source metadata remains 0.43.10 / versionCode 57. A full-source CI run compiled Kotlin and executed 192 unit tests; one unrelated brightness test failed because it expected a 100% clamp to return 3 instead of 100. Corrected that assertion in commit `e5b60f736dfdcd4498f31a0165baefebea3d5411`; the rerun (workflow run `44925993154`) is pending.
- APK assembly/installation and physical-device verification have not yet been completed.

## Phase A–H review

The eight phases are present in source and have dedicated pure/unit-test coverage where applicable. They are source-complete, not build- or device-verified.

1. **A — Arabic normalization and architecture audit:** shared Arabic matching normalization; original dictated payload remains separate; typed interpretation boundary retains deterministic parser/planner backends.
2. **B — Intent and context:** intent domains, clarification state, short-lived metadata-only dialogue context, same-app and same-screen reference checks.
3. **C — Speech lifecycle:** explicit recognition states, recognizer generation guards, watchdog/backoff, Arabic provider request, optional strict on-device recognizer path when Android reports one.
4. **D — Screen intelligence:** ambiguity-aware live target matching, Accessibility/OCR text fusion, fresh package/screen-scoped result and target references.
5. **E — Dictation and text editing:** literal-first dictation, explicit wake phrase for commands during dictation, verified edits, unique phrase replacement, exact-field undo, explicit send only.
6. **F — Adaptive control:** bounded one-step-at-a-time scrolling, live fingerprint progress checks, stop after one no-progress step.
7. **G — Learning:** local action-shape counters only, freshness window, evidence-based reliability, bounded retries, no learning from cancellation/ambiguity/unverified outcomes.
8. **H — Privacy and hardening:** privacy-filtered bounded diagnostics, no persistent screen labels/transcripts/OCR text, temporary context lifetimes, duplicate-send guard, permission/modal pause behavior.

## Browser navigation and interruption recovery in 0.43.0

- Added Arabic and English next/previous browser-tab commands.
- Kept actions restricted to the fixed browser allowlist and explicit localized/accessibility labels; there is no generic arrow or tab-card fallback.
- Added a durable interruption marker with step counts, timestamp and foreground package metadata only.
- Process recovery reports the interrupted step but does not replay any action. The user must issue the task again because task text and payloads are intentionally not persisted.
- Added in-process SHA-256 duplicate-action guards for every non-send task step; send retains its separate payload-aware duplicate guard. Retries inside the same task step remain possible.
- Task completion, explicit cancellation and stop-listening clear the marker.

## Integration review and correction in 0.42.0

- A source-level compile defect was found in `SahabVoiceService.searchCurrentApp`: it referenced `adaptiveRetryBudget`, which was local to `executePlan` and therefore out of scope.
- Fixed by passing the already-calculated bounded retry budget as an explicit parameter and using that parameter inside the helper.
- Retry semantics and bounds were not changed.
- Incremented versionName/versionCode to 0.42.0 / 46.
- Updated the source audit and roadmap baseline so they no longer report 0.23.0 or 0.37.0 as current.

## Remaining verification boundary

- No Gradle build, unit tests, lint, GitHub Actions, APK installation, or physical-device test was run. This is intentional; the user performs builds.
- The compile-scope defect is corrected in source but only a user-run build can confirm the complete project compiles.
- Unit tests exist for Arabic normalization, intent/context, recognition lifecycle, screen target matching/fusion/result memory, text editing, adaptive scrolling, task state and skill learning. Their current pass/fail state is unknown until run.
- Android provider behavior, Arabic dialect/noise recognition, work/cloned profiles, TTS/audio focus, OCR redaction, Accessibility behavior and cross-app task execution remain device-dependent.
- Android's normal SpeechRecognizer provider may process audio remotely. `EXTRA_PREFER_OFFLINE` is only a hint; strict local-only recognition depends on a compatible on-device recognizer.
- Tesseract language models are downloaded to app-private storage on first OCR use; recognition is local after setup. ChatGPT handoff requires network access and is user-directed.

## Next work

- Continue deeper browser navigation only where browser-specific accessibility controls can be identified uniquely and safely.
- True continuation after process death remains intentionally unsupported: storing task text would violate the privacy contract, while replaying an unknown in-flight action could duplicate an irreversible effect.
- Remaining platform-dependent and physical-device validation items are listed in `DEVELOPMENT_ROADMAP.md`.
- Do not mark release-ready until the user-run build/tests and the Android 16 / OxygenOS device matrix pass.


## Universal Interaction Engine 2.0 — 2026-11-24

- Architecture approved and recorded in [`docs/UNIVERSAL_INTERACTION_ENGINE.md`](UNIVERSAL_INTERACTION_ENGINE.md).
- **Current phase: A — source audit in progress.** This is not yet an implementation-complete or device-verified feature.
- Confirmed current owners for interpretation/planning, Accessibility editing, clipboard, action verification, and skill outcome learning. Reuse these owners; do not add parallel services or duplicate implementations.
- Initial gaps: no registered SAHAB `InputMethodService`; the direct focused-field `ACTION_SET_TEXT` path needs caller-level/postcondition audit; skill counters are SharedPreferences-backed rather than SQLite; no dedicated Drive two-way sync was found in the inspected main tree.
- Architecture and delivery phases A–H, typed action vocabulary, transaction lifecycle, route policy, privacy constraints, and device acceptance criteria are documented in the new design contract.
- Main-only workflow preserved. No feature branch or pull request created.
- No application source code changed in this checkpoint. No Gradle build, tests, lint, GitHub Actions, APK install, or physical-device test was run.
- **Next checkpoint:** finish Phase A call-path/target/focus/verification audit and publish a file-by-file implementation plan before changing runtime code.


### Phase A — call-path audit update (2026-11-24)

- Traced planned-task text entry: `VoiceInputRouter` → `SahabBrain` → `SahabTaskPlan` → `VoiceTaskPlanExecutor` / `VoiceTaskStepRunner` → `VoiceTaskTextInputHandler` → Accessibility service facade → `AccessibilityTextEditingController`.
- Confirmed that planned-task typing waits for a fresh focused-field read and checks exact text plus foreground package before advancing. Sending remains a separate action with a duplicate-send guard and no automatic retry.
- Traced dictation append to the existing verified text-edit helper. Existing direct edit operations remain outside the planned-task action vocabulary and need their parser/executor map completed.
- New audit risks recorded in the architecture document: current task verification does not bind the pre/post observations to a stable field identity or screen generation; the shared focused-editable query does not itself enforce visibility/enabled state; some callers add those checks while others do not; clipboard and direct edit paths need the same target/session audit.
- These are documented risks, not yet patched. No runtime source changes, builds, tests, lint, Actions, APK installation, or device tests were performed.
- Phase A remains **In progress** pending the complete direct-command/edit caller map, screen/focus generation design, and test-by-test gap analysis.


### Phase A — direct commands, search, and test-coverage audit (2026-11-24)

- Mapped explicit command path: `VoiceInputRouter` → `SahabBrain` / `VoiceCommandParser` → `VoiceTextEditingCommandParser` → `SahabCommand` → `VoiceCommandExecutor` → `VoiceTextEditingCommandExecutor` → Accessibility service/controller.
- Confirmed existing distinct command support for select-all, delete, newline, undo, unique replace, range selection, copy, paste, and type. These legacy command types must be adapted, not duplicated.
- Mapped the separate search-field entry/submission path and recorded that search entry does not verify the resulting text or bind verification to the same field; search submission currently has acceptance evidence rather than confirmed result-change evidence.
- Confirmed direct send is separate from writing, guarded against rapid duplicate sends, and is not automatically retried after an unconfirmed outcome.
- Mapped existing test coverage in `VoiceCommandParserTest`, `TextEditingPolicyTest`, `VoiceTaskActionVerifierTest`, and `SkillLearningPolicyTest`. No tests were executed.
- Added ranked P0/P1/P2 risks and an explicit test-gap map to `docs/UNIVERSAL_INTERACTION_ENGINE.md`.
- Phase A remains **In progress**: final review still needed for service facade methods, lifecycle/window generation signals, and task retry/cancellation behavior.
- No runtime source changed; no build, test, lint, Actions, APK install, or device test was run.


### Phase A — retry and lifecycle review (2026-11-24)

- Confirmed planned-task typing dispatches through the raw Accessibility `ACTION_SET_TEXT` Boolean, then performs a delayed exact-text/same-package verification before advancing.
- Confirmed retries are limited to an initial false dispatch result and governed by the retry policy; an accepted-but-unverified write stops the task and does not trigger another write or send.
- Recorded the remaining generation-token gap: the Accessibility service captures screen context from events but does not expose a monotonically increasing interaction/window generation token for binding target discovery, mutation, and verification.
- Recorded the separate message-composer targeting path and the need to preserve old facade callers while introducing richer typed results.
- Phase A remains **In progress** until the composer target logic, remaining direct edit facade methods, and generation/cancellation boundary are fully checked. No source code changed and no build/test/device verification was run.


### Phase A — source audit closed; implementation sequence approved (2026-11-24)

- Completed the final review of the ChatGPT composer, generic focused-field resolver, search entry/submission, text-editing service facade, clipboard paste, Accessibility lifecycle, and task retry/cancellation boundaries.
- Verified that delayed retry callbacks return through `VoiceTaskPlanExecutor.runStep`, which checks the active task generation before any further work. Delayed write/send verification callbacks also check generation. No automatic retry occurs after an accepted-but-unverified write; send remains separate and is never automatically retried.
- Confirmed remaining high-priority implementation gaps: no stable target/window generation binding; generic resolver does not enforce unique + visible + enabled; ChatGPT composer and search write paths do not verify the same target after mutation; search submit has no result-change proof; clipboard lacks target/session binding; no registered IME.
- Updated `docs/UNIVERSAL_INTERACTION_ENGINE.md` with completed Phase A checklist, final findings, risk boundaries, and a minimal B1 → C1/C2 → E1/E2 → F1 → D1 → G1 implementation sequence.
- **Phase A source audit: complete. Phase B implementation: not yet started.**
- No application source code changed. No build, tests, lint, Actions, APK installation, or device test was run.


### Phase B1 — universal interaction contract foundation (2026-11-24)

- Added `app/src/main/java/com/sahab/assistant/UniversalInteractionContract.kt` with typed action vocabulary, input route, field sensitivity, immutable target bounds/snapshot, field capabilities, and privacy-minimized result metadata.
- Target identity comparison is strict across package, window, view ID, class, bounds, and generation. A generation mismatch invalidates the target even if other identifiers are reused.
- Capability gating requires editable, focused, visible, enabled, NORMAL-sensitivity fields and explicit support for the requested field action. SEND/SUBMIT/NAVIGATE cannot be executed through the field-write capability gate.
- Added `app/src/test/java/com/sahab/assistant/UniversalInteractionContractTest.kt` covering target identity/generation, invalid snapshots, normal write eligibility, and fail-closed sensitivity/focus/visibility/send cases.
- Legacy `SahabCommand` and `SahabTaskAction` remain unchanged; no caller migration or Android service behavior change in this step.
- GitHub file reads confirmed both new files are present on `main`. Source commits: `86ce43bf0441103039b6d38bcc86d875824a749d`; test commit: `f333376fe01366099b6a0cff8a912fd5b0e868e4`.
- Tests are authored but **not executed**. No Gradle build, lint, Actions, APK installation, or device test was run.
- **Next:** add pure compatibility mapping tests between existing task/command types and the new action vocabulary, then implement target-generation capture and unique field resolution before wiring any mutation path.


### Phase B2 — legacy action compatibility mapping (2026-11-24)

- Extended `UniversalInteractionAction` with distinct `COPY` and `UNDO` values to avoid conflating those commands with selection or formatting.
- Added `UniversalInteractionActionMapper.kt`, a pure adapter from the existing sealed `SahabTaskAction` and `SahabCommand` types.
- Task plans now have a defined compatibility mapping for WRITE, SEARCH, SEND, and NAVIGATE. Existing text-edit commands map to WRITE/COPY/SELECT/DELETE/INSERT/REPLACE/UNDO/SEND/NAVIGATE.
- Unrelated system/media/brightness/diagnostic/read commands deliberately return null; they are not pulled into the text-interaction layer.
- Added `UniversalInteractionActionMapperTest.kt` for task action coverage, text-edit command coverage, unrelated-command exclusion, and WRITE-versus-SEND separation.
- Source commit: `b42349e135c18ac74c212a973a2b2bd41a29293e`; test commit: `79c161223d8cffd0b99964c754a68eba8d528e42`.
- No planner, parser, task executor, Accessibility service, or existing command dispatch behavior changed.
- Tests authored but not executed. No build, lint, Actions, APK installation, or physical-device test was run.
- **Next:** implement unique focused-editable resolution and target snapshot capture at the Accessibility service boundary; only then migrate a single write path to use the new target contract.


### Phase C1/C2 — unique target policy and Accessibility generation (2026-11-24)

- Added `InteractionFieldResolver.kt` with a pure single-eligible-candidate rule: editable + focused + visible + enabled + NORMAL sensitivity; ambiguous candidate sets fail closed.
- Added `InteractionFieldResolverTest.kt` covering unique resolution, no candidate, multiple candidates, and password/OTP/protected/unknown sensitivity rejection.
- Added `AccessibilityNodeQueries.findUniqueFocusedEditable` as an opt-in tree resolver. It checks node visibility/enabled/focus/editability, excludes password fields, and classifies OTP/verification autofill hints as sensitive. The legacy first-match method remains unchanged until callers can be migrated safely.
- Added `InteractionGenerationTracker.kt` and tests. The monotonic counter advances on package changes, window-state/windows changes, view focus changes, and service lifecycle invalidation; it stores no user content.
- Integrated generation tracking into `SahabAccessibilityService` and added content-free focused-target snapshot capture with package, window ID, view ID/class, bounds, and generation.
- Commits: resolver `2895af811900db9089e284b97a2e98c104bf7cde`; resolver tests `fdf47988c951519de75fc9cacdbbb0d5850d2ced`; tracker `9b9f572a88a44b9b835b45a7634f88fa44782a13`; tracker tests `a08bdd7d5acabeea76aded9ec69be93dc231eed9`; Accessibility integration `5bcb2a29abc2c04162e43df6ad8b8f035b50aaf5`.
- No existing mutation caller has yet been switched to the new resolver/snapshot. This avoids changing dispatch semantics before same-target verification and retry handling are migrated together.
- Tests authored but not executed. No Gradle build, lint, Actions, APK installation, or device test was run.
- **Next:** migrate one verified write path to capture a pre-action target snapshot, perform one action, re-resolve exactly one target, require identical snapshot/generation and exact postcondition, and return AMBIGUOUS without retry when acceptance cannot be verified.


### Phase E1 — first target-bound Accessibility write transaction (2026-11-24)

- Added `typeIntoFocusedFieldTransaction` to `AccessibilityTextEditingController` and exposed it as an opt-in service API `SahabAccessibilityService.typeTextTransaction`.
- The new path resolves one safe focused editor, captures its immutable target identity/generation, checks generation freshness, performs exactly one `ACTION_SET_TEXT`, re-resolves the field, and verifies the exact text only when the full target snapshot is unchanged.
- Accepted writes with missing/replaced/stale targets return AMBIGUOUS. No second mutation or automatic retry is issued. Same-target exact mismatch returns VERIFIED_FAILURE; same-target exact match returns VERIFIED_SUCCESS.
- The result carries only action/outcome/route/target/evidence/reason metadata and never returns the user's text.
- Existing Boolean/Pair APIs and task execution remain unchanged pending caller-by-caller migration and retry policy updates.
- Commits: controller transaction `666ae1c0b0adcd695f6c226902f39cd2a919be89`; service exposure `2a3fd17eac1fcd449134ce8b89a8a387d9a2c17d`; controller owner type correction `c15c0ca71cbf56000a6f2dc9d64e27dc2d760ba6`.
- Tests authored earlier for resolver and generation but not executed. No Gradle build, lint, Actions, APK installation, or device test was run.
- **Next:** inspect all callers of the verified-write API, then migrate exactly one task/dictation path while preserving cancellation generation checks and ensuring AMBIGUOUS never triggers retry. After that, apply the same target/session contract to search and clipboard.


### Target identity refinement (2026-11-24)

- Refined `identifiesSameTarget`: stable resource view IDs now remain the primary node identity across geometry changes caused by editor expansion; package, window, class, and generation must still match.
- Bounds remain a strict fallback identity only when both snapshots have no stable view ID.
- Updated contract tests for stable-ID resize tolerance and geometry-only fallback matching.
- Commits: contract `5251ac3eab3e729d909b24e821b4733a794bf7ce`; test `cc38f49f7cffc0fa6dd98b2b77b2aa18c1e08cb4`.


### Phase E1/F1 — planned-task write path migration (2026-11-24)

- Updated `VoiceTaskTextInputHandler.executeTypeText`: ordinary planned `TypeText` actions now call the target-bound one-shot transaction instead of the legacy Boolean write method.
- The handler verifies it still owns the task generation before dispatch and proceeds to the next step only for `VERIFIED_SUCCESS`.
- Both `VERIFIED_FAILURE` and `AMBIGUOUS` stop the task. Neither outcome triggers the legacy retry loop; an ambiguous write cannot be repeated and cannot flow into the separate SendMessage step.
- The later send guard's package identity now comes from the verified transaction target snapshot.
- ChatGPT-specific composer typing intentionally remains on its specialized legacy path pending an equivalent composer-specific target snapshot/verification implementation.
- Source commit: `4ce830e5162255c7ed090ee4bfbaf0417aaf24ad`.
- No Gradle build, unit tests, lint, Actions, APK install, or device test was run.
- **Next:** migrate the ChatGPT composer path using its specialized candidate ranking but strict unique-target and same-target postcondition; then migrate search entry and clipboard paste with focus/generation checks. Keep irreversible SEND isolated and never retry it.


### Phase E2 — ChatGPT composer migration (2026-11-24)

- Added a target-bound ChatGPT composer transaction in `AccessibilityTextEditingController`, preserving the existing contextual phrase and geometry ranking but requiring a unique focused candidate.
- The transaction performs one `ACTION_SET_TEXT`, then verifies the exact value on exactly one focused editable candidate and confirms the same package/window/view identity/generation.
- Added instance and companion facades in `SahabAccessibilityService`.
- Updated `VoiceTaskTextInputHandler` so every planned TypeText action (including ChatGPT-only composer actions) uses a transaction and only proceeds on VERIFIED_SUCCESS. Removed the obsolete legacy Boolean/retry branch from this task path.
- AMBIGUOUS and VERIFIED_FAILURE terminate the task; no automatic repeat or implicit send.
- Commits: `882e981af8190c2ac717b423c5f299d8ca6ebb3e`, `ec2a6a334ed2d7fd4eeacf43a2e00b99bb1d92cf`, `69f443e8d0e173dfdecc4f3fae37fb5618d5b0fa`, `c39b8a4e834b1856f5b7e0ed23d72be49eeebd9d`, `3fc7e648178f4daf59910e5433a71f366905db7b`.
- No build, unit tests, lint, Actions, APK installation, or device test was run.
- **Next:** migrate search-field entry using a dedicated search-target transaction; then address clipboard paste and shared session/lease coordination.


### Phase E3 — planned in-app search migration (2026-11-24)

- Added a target-bound SEARCH transaction to `AccessibilityInteractionController` and exposed it through `SahabAccessibilityService`.
- The search resolver requires a unique semantic search candidate and checks visible/enabled/editable/non-password state. It requests focus, re-reads the tree, verifies a unique focused search field, snapshots identity/generation, performs one text mutation, then verifies the exact query on the same target.
- Migrated `VoiceTaskSearchHandler` to the transaction API. It retries only safe pre-mutation discovery/focus failures; AMBIGUOUS and other post-dispatch failures stop without a second write. Search submit stays separate and runs only after verified query entry.
- Existing result verification remains conservative: visible interactive results are required for VERIFIED_SUCCESS.
- Commits: `31272b71d3f8b7a824c4f0be0b7cbbddda8551c1`, `200a92e3bfc351666f4e71640492042855203c8d`, `a0e37144559a2e5b23ebb473dd279a8c4acb9008`.
- No build, unit tests, lint, Actions, APK installation, or device test was run.
- **Next:** review search target identity behavior under focus-generation changes; then migrate clipboard paste and editing actions to target-bound transactions with no duplicate mutation on ambiguous outcomes.


### Search verification freshness refinement (2026-11-24)

- After verified query entry, the handler invokes the separate search-submit action once. A rejected submit stops immediately with no resend.
- After accepted submit, the handler waits 700 ms, re-checks task generation, then reads visible interactive results. No readable results means AMBIGUOUS; it is not reported as verified success and no automatic resubmission occurs.
- Commit: `eb24b9e2e72feff62299b62e016ce0e2f25e3e9d`.
- No build, tests, lint, Actions, APK installation, or device test was run.


### Phase E4 — target-bound clipboard paste (2026-11-24)

- Replaced the old focused-field paste Boolean implementation with pasteIntoFocusedFieldTransaction, returning typed INSERT / CLIPBOARD outcome metadata.
- The transaction requires a unique focused, visible, enabled, non-sensitive editable field; captures package/window/view identity/bounds/generation; validates the selection range; and computes the expected resulting text in memory.
- ACTION_PASTE is dispatched once. An accepted action is verified only against the same target and exact expected text. Missing/changed target is AMBIGUOUS and cannot fall through to another mutation.
- The ACTION_SET_TEXT fallback is permitted only when Android explicitly rejects ACTION_PASTE, and only after re-resolving the same target and confirming the generation has not changed. The fallback is also one-shot and target-verified.
- Clipboard payload is never copied into diagnostics, learning, or result metadata. Paste does not clear or overwrite the clipboard. Copy and ChatGPT code-block copy paths were not changed.
- Migrated VoiceTextEditingCommandExecutor to consume typed outcomes and explain AMBIGUOUS separately; no automatic paste retry.
- No Gradle build, unit tests, lint, GitHub Actions, APK installation, or physical-device test was run. Source was reviewed before edits; runtime verification remains pending.
- **Next:** migrate direct editing operations (selection, deletion, replace, append, undo) from first-match Boolean helpers to the same unique-target/snapshot/one-shot/postcondition contract, then add a shared session lease to serialize concurrent input routes.


### Phase E5 — target-bound direct text editing (2026-11-24)

- Upgraded the shared text-edit mutation helper used by delete-previous-word, delete-selection, clear-field, newline insertion, unique replace, append, and undo.
- Before mutation, the helper now re-resolves exactly one focused visible enabled non-sensitive editable target, confirms the caller's original node resolves to the same target, checks the unchanged pre-edit text and interaction generation, then dispatches one ACTION_SET_TEXT.
- After acceptance, it re-resolves the unique target and requires the same package/window/view identity/class/generation plus exact expected text before reporting success or recording undo history.
- Direct type-text compatibility methods now delegate to the target-bound write transaction rather than dispatching raw ACTION_SET_TEXT.
- Legacy Boolean APIs remain for compatibility; no automatic retry was added. The focused-field read used by the compatibility Pair method occurs only after a verified transaction.
- No Gradle build, unit tests, lint, GitHub Actions, APK installation, or physical-device test was run.
- **Next:** migrate selection-only operations (select-all and range selection) to same-target verification of selection offsets, then introduce a shared interaction lease to serialize concurrent routes.


### Phase E6 — same-target selection verification (2026-11-24)

- Added typed SELECT transactions for select-all and anchored range selection.
- Both paths require a unique focused, visible, enabled, non-sensitive editable target and validate UTF-16 selection offsets before dispatch.
- ACTION_SET_SELECTION is dispatched once; exact start/end offsets must be observable on the same target snapshot afterward.
- Missing or changed post-action targets return AMBIGUOUS and do not trigger another selection attempt. Existing Boolean facades now delegate to the typed transactions.
- No Gradle build, unit tests, lint, GitHub Actions, APK installation, or physical-device test was run.
- **Next:** add shared interaction-session ownership so Accessibility, clipboard, and the future IME route cannot mutate one editor concurrently; then add tests for the pure session/lease policy.


### Phase E7 — shared mutation session ownership (2026-11-24)

- Added InteractionSessionCoordinator with a synchronized process-local single-owner lease keyed by a monotonic lease ID and content-free target snapshot/route metadata.
- Integrated lease acquisition across focused-field typing, ChatGPT composer typing, in-app search entry, clipboard paste/fallback, direct text edits, and select-all/range selection. The lease covers dispatch and immediate same-target verification.
- Every transaction revalidates target identity and generation after acquiring the lease and before mutation. A busy lease fails closed without dispatch. Lease release is guaranteed in finally and stale lease IDs cannot release a newer owner.
- Added InteractionSessionCoordinatorTest for single-owner exclusivity, stale release protection, non-identifiable target rejection, busy-path non-execution, and exception-safe release.
- The lease is process-local and currently global across editor targets. Future IME and other in-process adapters must use the same coordinator; cross-process coordination is not claimed.
- Tests authored but not executed. No Gradle build, lint, GitHub Actions, APK installation, or physical-device test was run.
- **Next:** perform a focused integration audit of all remaining raw ACTION_SET_TEXT / ACTION_PASTE / ACTION_SET_SELECTION call sites and migrate only the remaining editor mutations; then add adapter/IME contract wiring without registering or enabling an IME until its lifecycle implementation is complete.


### Phase E8 — mutation call-site integration review (2026-11-24)

- Re-read the primary editor mutation owners and their task/command entry points after E4–E7.
- Confirmed that the raw ACTION_SET_TEXT, ACTION_PASTE, and ACTION_SET_SELECTION calls in the inspected editor owners are located inside target-bound transaction paths protected by InteractionSessionCoordinator. The paste fallback is reachable only after explicit ACTION_PASTE rejection.
- Confirmed that SEND and search SUBMIT remain separate explicit actions and are not inferred from a successful editor mutation.
- Scope note: this was a focused source-level review of the editor owners and their main callers, not a full build, static-analysis run, exhaustive repository-wide search, or device test.
- No Gradle build, tests, lint, GitHub Actions, APK installation, or physical-device test was run.
- **Next:** complete a repository-wide search for any alternate text mutation adapter, then begin the IME adapter contract/lifecycle work without enabling or registering an incomplete IME.


### Phase E9 — InputMethod adapter admission contract (2026-11-24)

- Extended the existing universal interaction contract with InputMethodEditorSnapshot and InputMethodRoutePolicy; no duplicate IME service or speculative keyboard module was created.
- The policy requires matching package and Accessibility target identity/generation, NORMAL sensitivity, supported ordinary editor class, valid selection offsets, an available InputConnection, and bounded non-empty text length.
- Explicitly rejects password variations, OTP/unknown/protected fields, stale/mismatched targets, unsupported input types, unavailable connections, and invalid payload lengths.
- Added InteractionSessionCoordinator.acquireInputMethodLease() so an eventual InputMethodService obtains the same process-wide mutation lease under INPUT_METHOD route ownership after passing admission.
- Added four policy tests to UniversalInteractionContractTest and two lease integration tests to InteractionSessionCoordinatorTest. Tests are authored but not run.
- IME service registration and UI are intentionally deferred. The current contract does not yet dispatch InputConnection mutations and does not claim IME readiness.
- No Gradle build, tests, lint, GitHub Actions, APK installation, or physical-device test was run.
- **Next:** implement the actual InputMethodService lifecycle and minimal user-controlled input surface; capture EditorInfo without persisting sensitive metadata, verify the active Accessibility target before and after commitText, and register the service only when the full one-shot transaction and user enablement flow are implemented.


### Phase E10 — voice-first InputMethodService integration (2026-11-24)

- Added SahabInputMethodService with a minimal voice-first input surface; it reuses the existing SahabVoiceService and adds no speech engine or second microphone owner.
- Added an explicit ACTION_START_DICTATION entry point so the IME's user action starts the existing voice service in dictation mode.
- Added a package-bound Accessibility window resolver so the IME can identify the focused application editor while the system IME window is shown.
- Implemented a one-shot InputConnection commit transaction: read current EditorInfo/extracted selection, verify matching package and safe target, acquire the INPUT_METHOD lease, revalidate editor/target/selection, call commitText once, then verify exact inserted text before the cursor and the expected collapsed selection on the same target.
- Integrated VoiceInputRouter to prefer the IME transaction only when the SAHAB IME has an active editor. Accessibility append remains the route when the IME is not active. A failed or ambiguous IME dispatch never falls through to a second mutation route.
- Registered the service with BIND_INPUT_METHOD and Arabic subtype metadata. Android still requires the user to explicitly enable/select SAHAB; no default keyboard is changed programmatically.
- No Gradle build, unit tests, lint, GitHub Actions, APK installation, or physical-device validation was run. InputConnection behavior and active-window target resolution require testing on OnePlus 13 / Android 16 and representative third-party editors.
- **Next:** audit the complete IME lifecycle and editor sensitivity classification, add focused transaction tests around the pure pre/postcondition policy, then provide an in-app shortcut to Android input-method settings only after verifying the existing settings UI conventions.


### Phase E11 — IME sensitivity and postcondition hardening (2026-11-24)

- Extended AccessibilityNodeQueries sensitivity classification to inspect autofill hints, hint text, content descriptions, and view resource IDs for OTP/verification semantics. The strings are transient classification inputs only; they are never copied into snapshots, logs, or learning memory.
- Added InputMethodRoutePolicy.isCommitVerified and routed the service's postcondition through it. Verification requires exact inserted text immediately before the cursor and the expected collapsed selection, with integer overflow protection.
- Added pure tests for exact success and text/cursor/selection/overflow mismatch cases.
- Limitation retained: an unlabelled OTP field with ordinary inputType and no semantic/accessibility metadata cannot be reliably distinguished from ordinary input using Android editor metadata alone.
- No Gradle build, unit tests, lint, GitHub Actions, APK installation, or physical-device test was run.
- **Next:** complete a source-level compile-risk review of the new IME APIs and lifecycle, then add a settings shortcut and manual device test instructions; actual IME use remains unverified until the app is built, installed, and explicitly enabled by the user.


### Phase E12 — cross-window editor ambiguity guard (2026-11-24)

- Tightened the package-bound editor resolver used by IME transactions: it now gathers candidates across matching application windows and accepts exactly one safe focused editor overall.
- Multiple matching focused editors across windows return no target instead of selecting the first candidate.
- No build, tests, lint, Actions, APK installation, or device test was run.


### Phase E13 — user-controlled IME settings entry (2026-11-24)

- Added a dedicated “تفعيل لوحة سحاب الصوتية” button to the existing home-screen settings group in SahabMainScreenBuilder.
- MainActivity opens Android Settings.ACTION_INPUT_METHOD_SETTINGS through the existing safe settings launcher and status reporting path.
- The shortcut does not silently enable SAHAB or change the default keyboard. The user remains in control of enabling and selecting the IME.
- Added the shortcut without changing existing settings callbacks or first-run accessibility behavior.
- No Gradle build, tests, lint, GitHub Actions, APK installation, or device test was run.
- **Next:** execute the documented manual device-validation plan after the user explicitly enables SAHAB on the test device; then continue migrating remaining interaction routes and improve the IME's editor lifecycle feedback.


### Phase E14 — IME discoverability metadata (2026-11-24)

- Added the localized IME description resource to the registered Android service declaration so the system input-method settings can display what SAHAB's voice-first keyboard does.
- This is descriptive metadata only; it does not alter enablement, selection, permissions, or default keyboard state.
- No build, tests, lint, Actions, APK installation, or device test was run.


### Phase E15 — editor-bound dictation lifecycle (2026-11-24)

- Added an explicit dictation-session target to the voice-first IME. The user must start dictation from the SAHAB IME while a safe active editor is present; the target identity and generation are captured before the speech service is started.
- Every IME commit now requires the currently focused editor to still identify as that captured target. A changed field/window/generation or missing session is rejected before InputConnection dispatch; the IME does not redirect late speech to a newly focused field.
- Starting a new editor input session clears the prior target and requests dictation-mode shutdown when an old IME-bound session existed. Finishing an editor session also requests dictation-mode shutdown before clearing the captured target; destroying the IME clears the target.
- Added a dedicated “إيقاف الإملاء” control and ACTION_STOP_DICTATION. It exits dictation mode without conflating that action with the separate full voice-service stop command. The existing always-listening service, if active, remains available according to its own state.
- This is a conservative IME-bound session guard. The Accessibility fallback path used when SAHAB IME is not active remains governed by its existing focused-field transaction and still needs equivalent session-at-start binding before it can provide the same stale-result protection.
- No Gradle build, tests, lint, GitHub Actions, APK installation, or physical-device test was run.
- **Next:** add a pure, deterministic session-binding policy test and audit recognition-result callbacks for late results after ACTION_STOP_DICTATION; then validate on Android 16 before claiming runtime reliability.


### Phase E16 — stale recognition-result invalidation (2026-11-24)

- Added a monotonic dictation-mode generation to SahabVoiceService. Each active-mode transition advances the generation; service stop/destruction also invalidates the current mode.
- Each recognition cycle captures the mode generation at start. A final result is discarded if dictation/command mode changed while that recognition cycle was in flight, rather than being reinterpreted under the newer mode.
- Routed the IME stop action, VoiceInputRouter mode changes, task executor mode changes, and full service shutdown through the same state setter so invalidation is consistent.
- This closes the identified late-result path where speech captured during dictation could otherwise arrive after the user stopped dictation and be interpreted as a normal command.
- No build, tests, lint, GitHub Actions, APK installation, or physical-device test was run.
- **Next:** inspect the Accessibility-only dictation route for equivalent session-at-start binding; then run the documented Android 16 device validation when explicitly requested.


### Phase E17 — recognition-start target binding for Accessibility and IME (2026-11-24)

- Each speech-recognition cycle that begins in dictation mode now captures a content-free focused-editor target snapshot before starting the recognizer. The IME target is preferred when SAHAB IME owns the active editor; otherwise the Accessibility focused-editor snapshot is used.
- Before a final transcript is routed, the service re-resolves the current target and requires exact target identity (package, window, view identity/bounds, class, and generation) against the recognition-start snapshot.
- Missing start targets and changed/missing current targets fail closed: the dictation mode is ended and the transcript is discarded before VoiceInputRouter can invoke either InputConnection or Accessibility mutation.
- Added a pure DictationTargetPolicy and tests for same target, changed package/window/view/generation, and missing/unidentifiable snapshots. Tests were added but not executed.
- This is a pre-routing guard; the existing Accessibility text transaction still performs its own target-bound revalidation immediately before and after mutation. It does not authorize sending or submitting.
- No build, tests, lint, GitHub Actions, APK installation, or device validation was run.
- **Next:** inspect whether recognition watchdog/error/restart transitions can preserve stale dictation context; then continue with target-bound clipboard paste and editing operations.


### Phase E18 — clipboard paste postcondition hardening (2026-11-24)

- Tightened the target-bound clipboard paste transaction: an accepted ACTION_PASTE or ACTION_SET_TEXT fallback is now reported VERIFIED_SUCCESS only when the full field text exactly matches the expected result and the editor exposes the exact collapsed cursor immediately after the inserted clipboard payload.
- If Android accepts the mutation but text or selection evidence is missing/mismatched, the outcome is AMBIGUOUS rather than VERIFIED_FAILURE. This prevents callers from interpreting an accepted but unverified mutation as a safe no-op and retrying it.
- The existing global interaction lease, unique safe focused-field resolution, target/generation revalidation, and explicit-rejection-only fallback remain in place. Clipboard payload is not logged or persisted by this transaction.
- Added pure tests for exact text/cursor success, text mismatch, cursor mismatch, unavailable selection, and overflow. Tests are added but unexecuted.
- No build, tests, lint, Actions, APK installation, or device validation was run.
- **Next:** complete the typed-result migration for direct delete/replace/undo operations, then audit their cursor/selection postconditions.


### Phase E19 — accepted Accessibility mutation ambiguity — 2026-11-24

- Re-audited the existing selection and direct text-edit paths before adding anything. Select-all and anchored range selection already use a unique focused safe editor, the shared lease, target/generation revalidation, and same-target selection-offset verification. Delete, clear, newline, unique replacement, append, and undo already share the target-bound one-shot text-edit helper; no parallel controller or duplicate transaction class was added.
- Corrected the outcome contract for accepted generic writes and accepted selection actions: if Android accepts the dispatch but the exact text/selection postcondition does not match, the result is now AMBIGUOUS rather than VERIFIED_FAILURE. Target loss/change after acceptance was already AMBIGUOUS and remains so.
- Added the pure AcceptedMutationPostconditionPolicy and deterministic tests. It returns VERIFIED_SUCCESS only when both target identity and the expected postcondition are verified; every other accepted-dispatch case is AMBIGUOUS.
- Existing direct delete/replace/undo compatibility APIs still return Boolean. Their executor deliberately maps false to an unconfirmed/ambiguous result and does not retry, but they do not yet expose full typed reason codes to callers. This is the next migration boundary.
- No build, unit tests, lint, GitHub Actions, APK installation, or device validation was run.


### Phase E20 — typed edit transactions and cursor verification (2026-11-24)

- Migrated delete-previous-word, delete-selection, clear-field, newline insertion, unique text replacement, append/dictation append, and undo to typed UniversalInteractionResult transactions. Existing Boolean facades remain for compatibility, while voice command execution now consumes typed outcomes directly.
- Each edit captures the original field text and selection offsets, resolves one unique safe focused target, acquires the shared Accessibility lease, and revalidates target identity, generation, text, and original selection immediately before dispatch.
- Each accepted text mutation is followed by a single explicit ACTION_SET_SELECTION to the planned UTF-16 cursor position. The controller then re-resolves the unique focused editor and verifies the same target, exact full text, and exact collapsed cursor before reporting VERIFIED_SUCCESS.
- If ACTION_SET_TEXT was accepted but the target/generation changes, the selection action is rejected, or text/cursor verification is missing or mismatched, the result is AMBIGUOUS. The executor reports that it will not retry automatically.
- Added TextEditPostconditionPolicy and tests for exact text/cursor matches, mismatches, non-collapsed selection, negative offsets, overflow, and supplementary Unicode characters.
- Undo history is still process-memory-only and is consumed only after the restored text and cursor are verified. The current undo operation restores the prior text with the cursor at its end; prior selection restoration is not yet captured.
- No build, unit tests, lint, GitHub Actions, APK installation, or device validation was run.
- **Next:** inspect other mutation routes (formatting, selection-based copy, and IME/accessibility cross-route coordination) for equivalent exact postconditions; then perform the Android 16 validation only when explicitly requested.

### Phase E21 — single-route dictation ownership guard (2026-11-24)

- Fixed a cross-route race in VoiceInputRouter: when the SAHAB IME owned the editor at the start of transcript routing, the transcript is now committed only through the IME transaction.
- If the IME session ends before commit, the transaction is unavailable, or its result is failure/ambiguous, dictation stops without falling through to Accessibility. This prevents a late transcript from being appended to a different field after the original IME editor disappears.
- Accessibility append remains available only when the IME did not own the editor at route selection and an Accessibility-focused field is available. The chosen route is not changed mid-transcript.
- This complements the recognition-start target guard and each route's own immediate target/generation validation; it does not claim atomic ownership across Android system callbacks.
- No build, unit tests, lint, GitHub Actions, APK installation, or physical-device validation was run.
- **Next:** continue auditing non-mutating selection/copy and formatting commands for explicit scope and reliable postconditions; preserve the rule that unsupported formatting must not be reported as successful.

### Phase E22 — focused-field clipboard copy boundary (2026-11-24)

- Tightened the ordinary CopySelection path: it now requires exactly one focused, visible, enabled, NORMAL-sensitivity editable target. Password/OTP and ambiguous editors are rejected by the shared resolver.
- Copy uses the selected UTF-16 range when valid; when no valid selection exists, the explicit copy request may copy only that same focused field's full value. It no longer falls back to scanning/copying arbitrary visible page text or the first editable node.
- The copy operation acquires the shared CLIPBOARD lease and revalidates target identity, generation, field text, and selection offsets immediately before writing the clipboard. It reports success only when the clipboard reads back the exact copied value.
- Added pure ClipboardCopyPolicy tests for selected-range behavior, focused-field fallback, missing/blank content, and size limits. Tests were added but not run.
- ChatGPT code-block copy remains a separate explicit-control workflow; this phase does not broaden its scope.
- No build, unit tests, lint, GitHub Actions, APK installation, or device validation was run.
- **Next:** inspect formatting commands and remaining copy/selection callers; unsupported formatting must fail clearly rather than infer success from an accepted click/action.
- Audited SahabCommand and VoiceTextEditingCommandExecutor: there are currently no explicit bold/italic/underline/strikethrough formatting commands or verified formatting transactions. Formatting is therefore not claimed as supported; future support must add an explicit command, capability check, and observable postcondition before reporting success.

### Phase E23 — typed clipboard copy transaction (2026-11-24)

- Migrated ordinary focused-field copy from a Boolean-only result to `copyFocusedTextTransaction(): UniversalInteractionResult`; compatibility Boolean wrappers remain for existing callers.
- The transaction requires one unique safe focused editor, captures the content-free target identity plus transient text/selection, acquires the shared CLIPBOARD lease, and revalidates target, generation, text, and selection before touching the clipboard.
- Clipboard update is a one-shot operation. Exact clipboard readback is required for VERIFIED_SUCCESS. If the write was attempted but an exception or readback mismatch prevents confirmation, the result is AMBIGUOUS; the voice executor does not retry automatically.
- VoiceTextEditingCommandExecutor now consumes the typed result and reports distinct precondition-failure versus ambiguous outcomes. No field content is added to diagnostics or persistent state.
- Hardened ClipboardCopyPolicy: only the explicit `(-1, -1)` no-selection sentinel or a valid in-bounds selection/caret is accepted. Partially missing, reversed, or out-of-bounds selection metadata is rejected instead of silently widening the copy to the entire field.
- Added tests for collapsed-caret full-field copy and malformed selection metadata. Tests were authored but not run.
- No build, unit tests, lint, GitHub Actions, APK installation, or device validation was run.
- **Next:** audit the dedicated ChatGPT code-block copy path for target binding and lease participation, then check all clipboard callers for consistent typed outcomes.


### Typed ChatGPT code-block clipboard transaction — 2026-11-24

- Migrated the dedicated ChatGPT code-block copy control from a Boolean click helper to a typed COPY transaction; Boolean compatibility facades remain.
- The resolver accepts only the explicit localized/English code-copy labels, requires exactly one visible enabled clickable control in the ChatGPT application window, and snapshots its package/window/node identity and interaction generation.
- The transaction acquires the shared CLIPBOARD lease, re-resolves the unique control after lease acquisition, confirms the same target and generation, and dispatches one click only.
- A rejected click is a definite failure. After an accepted click, a nonblank bounded clipboard value that differs from the pre-click clipboard is treated as evidence of a clipboard update. Missing, unchanged, or unreadable clipboard state is AMBIGUOUS; there is no retry.
- The actual code payload is inspected only transiently to establish clipboard state; it is never placed in result metadata, logs, learning, or progress documentation. If the copied code is byte-for-byte identical to the prior clipboard value, the result remains AMBIGUOUS because the available evidence cannot distinguish a successful identical copy from no update.
- The command executor now consumes the typed result and reports ambiguous outcomes separately. No automatic second click or fallback route exists.
- Source-level change only; no build, tests, lint, Actions, APK installation, or device validation was run.



### E25 — clipboard pre-dispatch race and post-click verification hardening — 2026-11-24

- Audited the unified clipboard controller, the command executor call sites, the service instance/static facades, and the shared interaction lease coordinator. The application clipboard operations are centralized in `AccessibilityClipboardController`; command paths for ordinary copy, ChatGPT code copy, and paste all consume typed transactions. Boolean methods remain compatibility wrappers and do not implement a second clipboard route.
- Found a paste race: clipboard text and field selection were captured before lease acquisition, but selection and clipboard contents were not both revalidated immediately before ACTION_PASTE. A clipboard update while waiting for the lease could therefore cause the operation to paste a different value than the one used to compute the expected postcondition.
- Paste now re-reads clipboard contents under the lease and validates exact field text, exact selection endpoints, target identity, generation, and exact clipboard payload immediately before dispatch. Any mismatch is a pre-mutation VERIFIED_FAILURE; no paste action is sent.
- ChatGPT code-copy now captures the previous clipboard value only after acquiring the lease, avoiding false success caused by a clipboard change that occurred while waiting. After the click is accepted, it also requires the ChatGPT window and generation to remain current before interpreting clipboard change as evidence. Accepted click with window loss is AMBIGUOUS and is never retried.
- Added pure policy coverage for unchanged field text, selection, and clipboard snapshot. Clipboard payload remains transient and is not logged or placed in result metadata.
- Source-level verification only. No build, tests, lint, Actions, APK installation, or device validation was run.


### E26 — undo restores the original selection, not merely the text — 2026-11-24

- Extended the process-memory-only undo entry to retain the exact UTF-16 selection start/end that existed before the edit. No field content or selection is persisted beyond the existing short-lived in-memory undo record.
- Undo now requires a valid original selection snapshot. If Android did not expose valid offsets at the time of the original edit, undo fails closed rather than silently placing the caret at the end or guessing.
- Generalized the edit transaction's postcondition to verify an exact selection range as well as exact text. Normal edits continue to request a collapsed cursor at their planned offset; undo requests the saved pre-edit range.
- Undo's selection is applied only after the restored text is accepted and the same target/generation remains valid; exact text, same target, and exact original selection must all be observed before the history entry is consumed.
- Added pure tests for valid/invalid saved selection ranges and exact undo selection postconditions.
- Formatting remains unsupported: this phase does not add bold/italic/underline/strikethrough commands because Android Accessibility does not expose a portable, verifiable formatting contract across arbitrary apps. The engine must not report formatting success without app-specific evidence.
- No build, unit tests, lint, GitHub Actions, APK installation, or device validation was run.


### E27 — explicit formatting intent and fail-closed execution — 2026-11-24

- Added typed SahabCommand.FormatText with BOLD, ITALIC, UNDERLINE, and STRIKETHROUGH styles, and mapped it to the universal FORMAT action.
- Added explicit Arabic and English voice phrases for those styles. Formatting requests are recognized as formatting intent rather than being mistaken for ordinary dictated text.
- Execution is deliberately non-mutating: the executor reports that formatting is not yet supported for the current target because no app-specific control/state capability and reliable postcondition are implemented. It does not click a guessed toolbar button, rewrite text, or claim success.
- Added parser tests for all four styles and mapper tests for FORMAT routing. Tests were authored but not run.
- This is intent recognition and safe refusal only; it does not implement rich-text formatting or change editor content.
- No build, tests, lint, GitHub Actions, APK installation, or device validation was run.


### E28 — formatting capability audit and app-specific safety gate — 2026-11-24

- Re-read the current command model, FORMAT mapper, voice editing executor, Accessibility node queries, app interaction profiles, existing parser tests, and the interaction-engine design on `main`.
- Confirmed that `FormatText` is parsed as explicit formatting intent and mapped to the universal FORMAT action, while `VoiceTextEditingCommandExecutor` deliberately performs no mutation and reports the capability as unavailable. This fail-closed behavior is retained.
- The inspected generic Accessibility path exposes text editing and selection actions, but no portable operation or attributable formatting-state postcondition for BOLD, ITALIC, UNDERLINE, or STRIKETHROUGH. App label vocabularies alone are not evidence that a formatting control exists or that applying a style succeeded.
- No app-specific formatting adapter with a verified before/after style-state signal was found in the inspected owners. Therefore this phase adds no guessed toolbar clicks, coordinate actions, markup insertion, or optimistic success result.
- Defined the minimum admission contract for any future app-specific implementation: one supported package/version profile; exactly one visible, enabled, identifiable formatting control bound to the same editor target and generation; a known selected-text range or explicit typing-style scope; a fresh pre-action style state; one dispatch under the shared mutation lease; and a fresh post-action observation proving the requested style on the same target/range. Missing or conflicting evidence must remain unsupported/ambiguous and must never trigger blind retry.
- Formatting remains separate from text insertion, clipboard operations, and message submission. No content, selected text, or screen text is added to diagnostics or learning.
- Documentation-only audit; no Kotlin source changes, build, unit tests, lint, GitHub Actions, APK installation, or device validation were performed.


### E29–E34 — selection, edit, and undo safety hardening — 2026-11-24

**E29 — app-specific formatting integration readiness**
- Rechecked whether the current repository contains an app-specific rich-text formatting adapter with attributable style-state verification. None was present in the inspected execution owners.
- No target application or editor version was specified for a first app-specific integration. A real integration cannot be safely selected by guessing. Formatting therefore remains recognized intent only and no generic toolbar click was introduced.
- The minimum admission contract remains the E28 gate: known app/UI profile, one semantic control, same editor target/generation, known selection/scope, shared mutation lease, and fresh verified style-state postcondition.

**E30 — unambiguous text-range selection**
- Added a pure range resolver that requires both text anchors to exist in order and each anchor to be unique in the field.
- The controller now rejects missing or repeated anchors instead of silently choosing the first plausible occurrence.
- Selection remains bound to the unique focused safe editor and is revalidated under the shared lease before dispatch; the selected offsets are verified afterward.

**E31 — invalid insertion-selection rejection**
- Changed the pure insertion-at-selection policy to return no plan when selection offsets are invalid. It no longer silently converts invalid selection metadata into an append-at-end operation.
- The newline command now reports a pre-dispatch failure for invalid selection metadata and does not mutate the field.
- Valid forward and reverse selections retain the existing replacement behavior.

**E32 — privacy-minimized undo identity**
- Undo field identity now uses structural metadata only: window ID, resource view ID when present, class, bounds, and interaction generation.
- Removed hint and content-description strings from the undo identity because applications may populate those attributes with user-provided or sensitive text.
- Undo entries from an earlier focus/window generation cannot be applied to a later editor session, even if the package and visible field geometry are reused.

**E33 — deterministic policy coverage**
- Added unit cases for repeated/missing/reversed text anchors and invalid insertion selections, alongside existing valid/reversed selection and unique-replacement cases.
- These tests were authored but not executed.

**E34 — source-level integration review**
- Re-read the changed policy, controller, test file, current command executor, mapper, and existing shared lease owner after edits.
- Confirmed the insertion policy has one production caller and that caller rejects null before dispatch; the range resolver is used by the range-selection transaction; undo identity is created and checked with the current interaction generation.
- No duplicate controller, new service, new external engine, or parallel mutation route was introduced.
- No build, unit tests, lint, GitHub Actions, APK installation, or device validation was run. Android editor implementations and range/selection behavior still require explicit runtime validation.

### E35–E38 — voice-route binding and context-scoped learning — 2026-11-24

**E35 — recognition-start route ownership**
- Each dictation recognition cycle now captures one immutable route/target binding: INPUT_METHOD when a live bound SAHAB IME dictation target exists, otherwise ACCESSIBILITY when one safe focused target exists.
- A missing target is not a wildcard. At final-result time the same route is re-resolved and must still identify the same package/window/view/class/generation. The service does not fall through to another route when the original route disappears.
- The binding object, not just a route label, is passed to VoiceInputRouter.

**E36 — target-bound multi-app dictation mutation**
- VoiceInputRouter validates the recognition-start target again before routing. IME ownership is reported only while the IME's own dictation session remains bound to that exact live editor.
- Accessibility append now accepts the expected recognition-start target and rejects a different package/window/editor before mutation. The existing edit transaction still revalidates target identity and generation under the shared lease and verifies the resulting text/cursor.
- IME target snapshots are exposed only when the active InputMethod editor still matches the target captured when the user started dictation. An editor switch or service/session loss cannot silently redirect the transcript.
- Tests cover route precedence, missing targets, generation changes, cross-package and cross-window changes. Existing InputMethod policy tests continue to cover text/number/phone/date input classes and protected/OTP rejection.

**E37 — app-recipe evidence freshness**
- App-specific navigation recipe timestamps are parsed and validated. Malformed, future-dated, or older-than-90-day evidence is not fresh.
- On the next verified observation, stale counters reset before adding the new result; stale success history cannot keep a recipe promoted to verified.
- Recipe promotion, the displayed verified-recipe count, and retry-budget lookup require fresh evidence.

**E38 — app-and-screen scoped adaptation**
- Adaptive retry lookup now uses the exact app package, task action-shape ID, and structural starting-screen fingerprint.
- When this scoped context exists, SAHAB does not borrow aggregate retry statistics learned in another app. Missing/stale app-screen evidence starts with the neutral bounded budget; generic aggregate learning is used only when no reliable app-screen context exists.
- Recipe identity tests prove that changing package, screen fingerprint, or task shape creates a different learning identity.
- Learning continues to store only action categories, counters, timestamps, package identity and structural fingerprints; no transcript, field value, message body, screen text or screenshot is persisted.

**Verification boundary:** source files and test cases were reviewed after the edits, but no Gradle build, unit tests, lint, GitHub Actions, APK installation, or device validation was run. Runtime behavior still requires the user's explicit test request on Android 16 and representative apps.


### E39 — bounded diagnostics recovery and local-data boundary — 2026-11-24

- Hardened the local diagnostics event envelope. Event identifiers are restricted to fixed uppercase reason codes; malformed stored entries, invalid timestamps, and non-Boolean outcomes are skipped instead of breaking the next write or display.
- The rolling history remains capped at 100 events, and the requested display count is clamped to the same bound. A malformed top-level JSON value is treated as an empty diagnostics history; the next event can be recorded normally.
- Added pure policy regression cases for event-code filtering, retention-window boundaries, display limits, and envelope validation.
- Audited the repository tree and persistence owners for Drive/cloud synchronization. No sync adapter, upload worker, or cloud-conflict protocol exists. No remote sync was invented or enabled; current navigation learning, diagnostics, and preferences remain local app-private data.
- The Android manifest keeps application backup disabled. This is not a cloud-sync feature and should not be described as one.

**Verification boundary:** E39 source and test additions are committed, but the new tests were not executed and no build, lint, Actions run, APK installation, or device test was performed.


### E39–E40 — diagnostics recovery and final source audit — 2026-11-24

**E39 — bounded local diagnostics recovery**
- Diagnostics now normalize event identifiers to fixed uppercase reason codes and ignore malformed persisted entries, invalid timestamps and non-Boolean outcomes during recovery/display.
- The rolling event list remains capped at 100; display requests are clamped to 1–100. A malformed JSON history no longer prevents a later valid event from being recorded.
- Added pure policy tests for event-name validation, retention boundaries, display limits and event-envelope validation.
- Audited repository persistence and workflow paths: no Drive/cloud sync adapter or conflict-resolution protocol exists. No remote upload was added. Manifest backup remains disabled.

**E40 — final source audit and release gate**
- Added `docs/SAHAB_E40_FINAL_AUDIT.md` with architecture ownership, R1–R10 disposition, E39 data-boundary findings, release verification steps and explicit non-claims.
- The audit records the actual state: intent/planning, perception, verification, learning, speech and safety are at varying partial/source-complete levels; app adapters, centralized risk gating, instrumented coverage, and device validation remain incomplete or unverified.
- E40 closes the planned source implementation/documentation sequence through this phase. It does not declare SAHAB release-ready.

**Verification boundary:** No Gradle build, unit tests, lint, GitHub Actions, APK assembly/installation, or Android 16 device test was run. All new tests remain authored but unexecuted. Do not mark the release gate passed until the audit checklist is completed.


### Device AI capability audit — OnePlus 13 / Android 16 (2026-11-24)

- Recorded the user-provided ADB evidence in `docs/DEVICE_AI_CAPABILITY_AUDIT.md`.
- Confirmed firmware feature declarations for Qualcomm AICore / SM8750 and OPLUS PAI, plus installed AIUnit and Google AICore packages. These are capability indicators, not proof of third-party model access.
- AIUnit package metadata lists `.core.AIUnitService` and optional native libraries `libaiboost.so`, `libaiboost_llm.so`, and `libaiboost_lvm.so`; however, the action resolver query returned no services and the exported state/client contract remain unverified.
- AICore inference/gateway services are protected by system binding permissions. No attempt was made to bypass them or request privileged grants.
- No QNN/HTP/SNPE filenames were found in the supplied search. Earlier DSP RPC/FastCV libraries do not establish an inference runtime or NPU access.
- **Integration decision:** do not add an undocumented AIUnit/AICore binding or native-library loader. Preserve SAHAB's existing interaction/OCR/speech routes. Any future device-AI provider must be optional, use a documented public API, pass runtime capability checks, and retain a deterministic fallback.
- Documentation only in this checkpoint. No Kotlin source, Gradle configuration, manifest permissions, or runtime behavior changed. No build, tests, lint, Actions, APK installation, service binding, or inference test was run.
- **Next gate:** verify AIUnit service exported/permission metadata and establish a supported client contract before considering a runtime adapter.

- Follow-up P0 source review aligned `currentApplicationRoot()` window ordering with the screen snapshot reader and focused-editor resolver: active application window first, then focused window, then layer. This avoids screen identity and interaction targeting choosing different application windows in multi-window states. Source-only change; no build/test/device validation was run.

## Screen-reader research and OCR wiring (2026-11-25)

- Reviewed the current Android screen-reading stack and external references: Android's official AccessibilityService guidance, Google's open-source TalkBack implementation, ML Kit Text Recognition v2 language coverage, and PaddleOCR PP-OCRv5 multilingual recognition documentation.
- Repository baseline inspected before this work: `main` at `ea71fd7314d0e71ced29f80df047d56525ba927e`, app version `0.43.11` / versionCode `58`.
- Fixed a missing runtime connection: the spoken `ReadScreen` command previously called the accessibility-tree-only reader even though the screenshot/OCR pipeline existed. It now calls `readScreenWithOcr`, merging Android semantic labels with visual text OCR.
- OCR now uses a crop derived from the current application root bounds, reducing keyboard/system-overlay text contamination. OCR word boxes are translated back to full screenshot coordinates so downstream geometry/fusion remains aligned. The full screenshot remains available to the optional visual candidate classifier; privacy redaction still occurs before OCR.
- Current OCR backends remain Tesseract Arabic+English and ML Kit Latin. Google's official ML Kit v2 list does not include Arabic, so ML Kit is not treated as an Arabic fallback.
- Research finding: PaddleOCR PP-OCRv5 publishes an Arabic mobile recognition model. It is a promising next OCR backend, but it is not yet integrated: a compatible text detector, Android/ONNX export, model integrity/provenance, APK/runtime size, latency and OnePlus 13 accuracy still need qualification before replacing or supplementing Tesseract.
- Visual icon limitation remains explicit: the 300-class catalog is a taxonomy, not a trained 300-class detector. The currently wired ONNX classifier is a narrow NAV_001 Back-button candidate classifier; it does not recognize arbitrary Android icons. No unverified model or guessed tap target was added.
- External references:
  - Android AccessibilityService and screenshot APIs: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
  - Android accessibility service guide: https://developer.android.com/guide/topics/ui/accessibility/service
  - Google TalkBack source: https://github.com/google/talkback
  - ML Kit Text Recognition v2 supported languages: https://developers.google.com/ml-kit/vision/text-recognition/v2/languages
  - PaddleOCR PP-OCRv5 multilingual models: https://github.com/PaddlePaddle/PaddleOCR/blob/main/docs/version3.x/algorithm/PP-OCRv5/PP-OCRv5_multi_languages.en.md
- Source-only change. No Gradle build, unit tests, lint, APK installation, or OnePlus 13 device validation was run. P0 remains open pending the user's real-device verification.

- Additional Arabic OCR candidate discovered after the initial review: `vladadu/pp-ocrv5-arabic-mobile-onnx` publishes a PP-OCRv5 mobile text detector plus an Arabic recognizer and dictionary as ONNX artifacts. Its model card records upstream PaddlePaddle model revisions, conversion tool/opset, and SHA-256 hashes. This is a stronger candidate for the next Arabic OCR backend than treating ML Kit as Arabic-capable; it remains a third-party ONNX export and must be independently validated on Android before adoption. Model card: https://huggingface.co/vladadu/pp-ocrv5-arabic-mobile-onnx
- The official PaddleOCR Android deployment sample demonstrates an ONNX Runtime end-to-end detector/recognizer architecture, but its documented Android demo is PP-OCRv6; Arabic PP-OCRv5 model pairing still needs compatible preprocessing, detection post-processing, Arabic CTC decoding/dictionary handling, and device benchmarks. Reference: https://www.paddleocr.ai/latest/en/version3.x/inference_deployment/cross_platform/android_deployment.html

## N1 — Native SAHAB knowledge notebooks (2026-11-25)

- Added KnowledgeNotebookStore.kt: local SQLite notebook/source registry, create/rename/delete notebook operations, source selection and deletion, timestamps, bounded counts and source-size limits.
- Added KnowledgeNotebookCrypto.kt: source bodies are encrypted at rest with a dedicated Android Keystore AES-GCM key. This key is separate from Gemini and DeepSeek API-key aliases.
- Added KnowledgeNotebookActivity.kt: notebook list/detail UI, create/rename/delete, add pasted text/notes, import UTF-8 TXT/Markdown through Android document picker, source selection, and question flow.
- Added NotebookQuestionComposer.kt: source-only prompt construction, injection boundary, strict question/source/prompt bounds and citation-index filtering.
- Added GeminiSearchClient.answerNotebookQuestion: sends only explicitly selected sources to Gemini through an Interactions request with no Search or File Search tool and store=false. The UI requires a second confirmation and names the selected sources before sending.
- Added the notebook entry to the main tools panel and Gemini/DeepSeek research settings; registered the activity in the manifest.
- Added import of previously saved article summaries as clearly labeled notebook sources, and an option to save a generated notebook answer as a local note with its question and source list.
- Added three source-level unit tests for selected-source isolation, size/source-count bounds and citation-index validation. Tests have not been run.
- Scope not yet implemented: URL extraction, PDF/DOCX/PPTX/image/audio import, remote File Search Store lifecycle, passage-level evidence verification, notebook export/import and enterprise Notebook API connection. Current numbered source references are model-suggested, not verified quotations.
- Official Google references reviewed: Gemini Notebook business API and source-management documentation, Gemini File Search Stores and Documents REST API, and Gemini API pricing. Notebook Enterprise is a separate business product/API requiring Cloud project/IAM/license; it is not assumed to be accessible with a standard Gemini API key.
- No build, unit tests, lint, GitHub Actions, Gemini API request, APK installation or OnePlus 13 validation was run. This is source-level implementation only.
## N1 continuation — encrypted local PDF intake (2026-11-25)

- Added a PDF picker to the native knowledge notebook using Android Storage Access Framework (ACTION_OPEN_DOCUMENT, application/pdf).
- Added a bounded PDF intake path (12 MiB maximum), basic %PDF- signature validation, SHA-256 metadata, and AES-GCM encryption with the existing Android Keystore notebook key. The encrypted bytes are stored under the app-private filesDir/knowledge-pdfs directory; only a source descriptor (opaque file ID, byte size and digest) is stored in the encrypted notebook source body.
- Added a dedicated pdf_binary source kind. Removing a PDF source or deleting its notebook removes the corresponding encrypted local file. The UI labels the source as a locally encrypted PDF and reports its stored byte size.
- PDF binary sources are deliberately excluded from the current text-only Gemini question composer. If a PDF is selected alongside text sources, SAHAB warns that the PDF will be excluded; if only PDFs are selected, it refuses the question rather than sending metadata as if it were document contents.
- This is local encrypted intake only. PDF decryption/viewing, OCR/text extraction, Files API upload, File Search indexing, page-level citations, duplicate-content detection and remote deletion are not implemented yet. Do not describe PDF question-answering as available.
- The picker import uses a bounded in-memory buffer capped at 12 MiB. It validates the file signature but does not fully parse PDF structure or bypass password/DRM restrictions.
- No build, tests, lint, live API requests, APK installation or OnePlus 13 validation was run. Source-level changes only; compile/runtime behavior remains unverified.
## N1 continuation — PDF vault integrity and recovery primitives (2026-11-25)

- Hardened encrypted PDF writes so a failed write removes its partial output file.
- Added bounded AES-GCM decryption for an already-imported PDF, including header validation, a maximum decrypted size, PDF signature validation, and authenticated decryption.
- Added SHA-256 integrity verification against the digest stored in the encrypted notebook source descriptor, with a per-source UI action to run the check.
- This is a local integrity/recovery primitive only. It does not parse PDF pages, perform OCR, upload to Gemini Files API, index with File Search, or create page-level citations.
- The verification action currently decrypts a bounded PDF into memory; the 12 MiB intake ceiling also bounds this operation. No plaintext temporary PDF is written to shared storage.
- No build, tests, lint, live provider calls, APK install or device validation was run. Runtime and compilation remain unverified.

## P1 continuation — consent-based PDF question answering in local notebooks (2026-11-25)

- Closed the previous PDF capability gap at the first useful level: selected locally encrypted PDF sources can now be attached directly to a one-shot Gemini Interactions request as native `document` input parts, alongside selected notebook text sources. This uses the documented Interactions input array shape (`type=text`, `type=document`, base64 `data`, `mime_type=application/pdf`) rather than attempting to OCR every PDF page on-device.
- The flow supports one to three selected PDFs with a combined decrypted size ceiling of 12 MiB per question. The app decrypts only after the user confirms the explicit provider-sharing dialog; bytes are held in memory and sent in the request body. The existing encrypted local copy remains the notebook source of truth.
- The UI now includes PDF sources in the selected-source question flow instead of silently excluding them. The confirmation lists each selected source and labels PDFs with their size and the fact that Google Gemini receives the document for analysis. Declining the confirmation does not send the content.
- Gemini is instructed to inspect document text and visual content (including tables, diagrams and scanned pages), answer only from the supplied notebook material, and avoid invented page numbers or quotations. The result UI explicitly warns that model-mentioned page numbers/citation markers are not independently verified quotations. The existing save-answer-as-note action remains available.
- This is a one-off inline document request: it does not create a Gemini Files API object or persistent File Search Store. No cloud notebook indexing, remote file retention, provider-side delete action, or machine-verified page citation mapping is implemented yet.
- The local PDF vault still enforces its 12 MiB import limit and authenticated AES-GCM decryption. The request additionally caps total selected PDF bytes at 12 MiB and at three documents. Larger documents need a future explicit Files API upload workflow with operation tracking and remote deletion.
- Official API basis: Gemini Interactions accepts an input array containing text and document content blocks; Google's file-input guide demonstrates inline PDF base64 input and documents a 50 MB PDF limit for that method. SAHAB intentionally applies a much smaller local limit. References: https://ai.google.dev/gemini-api/docs/file-input-methods and https://ai.google.dev/gemini-api/docs/interactions.
- No build, unit tests, lint, live Gemini request, GitHub Actions, APK installation, or OnePlus 13 validation was run. The Kotlin/API integration is source-level only and must be compiled and exercised before claiming the PDF analysis flow works on-device.

## P1 continuation — local evidence retrieval for notebook questions (2026-11-25)

- Replaced whole-source prompting for text-only notebook questions with a bounded local retrieval stage. Selected text sources are split into overlapping passages (about 900 characters, 120-character overlap); the question is normalized for common Arabic orthographic variants and diacritics, then passages are ranked by lexical term overlap and title matches.
- The retrieval pass scans up to the local notebook limits (30 selected sources / 120,000 combined characters), considers up to 240 candidate passages, and sends at most the 10 highest-scoring evidence passages to Gemini. This reduces irrelevant context and keeps the original selected-source boundary intact.
- Each transmitted passage receives a request-local evidence identifier such as `[E1]`. Gemini is instructed to cite those identifiers; the app strips identifiers that were not in the exact evidence set sent with the request and shows a local mapping from each accepted identifier to its source title and selected-source index.
- Mixed text + PDF questions use the same retrieved text passages alongside the selected inline PDF documents. Text evidence IDs are checked against the actual retrieved set. PDF page references remain model-reported and are not independently verified; no PDF page OCR/index or page-coordinate mapping is claimed.
- Added `NotebookQuestionComposerTest` coverage for Arabic matching, relevant-passage selection, rejection of unsupported questions, evidence-to-source mapping, and removal of invented evidence IDs. Tests were added but deliberately not run.
- Retrieval is currently deterministic lexical retrieval with Arabic normalization, not vector/embedding semantic search. It can miss paraphrases or synonyms with no shared terms. The next retrieval stage should add semantic candidate expansion/reranking and exact quotation verification without weakening local source selection.
- No build, tests, lint, live Gemini request, GitHub Actions, APK install, or OnePlus 13 validation was run. All changes remain source-level and unverified at runtime.
- Added a post-response quotation check for quoted spans: direct quotations are retained only when their normalized text appears as a continuous substring of one of the transmitted evidence passages. Non-matching quoted spans are explicitly relabeled as non-verbatim wording rather than being presented as exact quotations. This is a string-match safeguard, not a guarantee that every surrounding paraphrase is factually correct.
- The evidence retriever is intentionally lexical in this increment. It is not yet a vector database, cross-lingual semantic retriever, or learned ranking model; synonym-heavy questions may still need a follow-up semantic expansion/reranking stage.

## P1 continuation — stronger local notebook ranking (2026-11-25)

- Improved the existing local evidence ranker from raw term-overlap counts to a bounded TF/IDF-style score: distinctive terms contribute more than terms repeated across many passages, term frequency is saturated, and source-title / exact-question phrase matches add small boosts.
- Added source diversity to evidence selection: the first pass keeps at most three high-ranked passages per source before filling any remaining slots, reducing the chance that one long document crowds out all other selected sources.
- Kept the existing privacy boundary and request limits: retrieval still runs locally over only the user-selected notebook sources, and only up to ten selected passages are sent to Gemini. No whole-notebook upload or background cloud indexing was added.
- Added source tests for distinctive-term ranking and multi-source evidence diversity. Tests have not been run.
- Important limitation: this remains deterministic lexical retrieval with orthographic normalization, not embedding/vector semantic search. It cannot reliably infer unseen synonyms, paraphrases, or cross-language equivalence. The ONNX Runtime dependency present in the project is not by itself a semantic model; no compatible embedding model/tokenizer was found or bundled in this change, so no claim of semantic retrieval is made.
- No build, tests, lint, GitHub Actions, live API request, APK installation, or OnePlus 13 validation was run. Source integration only; compilation and runtime behavior remain unverified.

## P1 continuation — bounded bilingual synonym-aware notebook retrieval (2026-11-25)

- Added an explicit, auditable synonym-expansion layer before local passage ranking. It currently covers a small set of common Arabic/English concept groups (phones, vehicles, weather, images, AI/ML, charging/batteries, energy/electricity, health terms, food, prices, shopping, places, speed and common problem/error terms).
- Original question terms retain full weight; dictionary-expanded terms receive a lower weight (0.35), so a synonym match can recover a relevant passage without routinely outranking direct wording matches.
- Added conservative Arabic definite-article normalization for token matching and common phone possessive variants. The original question and selected sources remain local during retrieval; only the final bounded evidence passages follow the existing explicit Gemini-sharing confirmation.
- Added source tests for Arabic synonym matching (جوال / الهاتف) and Arabic-to-English retrieval (الطقس / weather). Tests were authored but not run.
- This is rule-based query expansion, not true semantic embeddings, neural reranking, morphology analysis or a general synonym ontology. It will not reliably understand arbitrary paraphrases; the vocabulary must be expanded carefully and reviewed to avoid ambiguous mappings. No model weights or tokenizer were added.
- Repository model inventory was checked: the only ONNX file currently present is the narrow nav_001_back_mobilenetv3_small.onnx navigation classifier. It is not a text embedding model and must not be repurposed for notebook search. The ONNX Runtime Gradle dependency alone does not provide semantic language understanding.
- No build, tests, lint, GitHub Actions, live Gemini request, APK installation or OnePlus 13 validation was run. Source changes remain uncompiled and unverified at runtime.

## P1 continuation — verify encrypted PDF integrity before provider sharing (2026-11-25)

- Closed an integrity gap in the one-shot PDF question flow: after authenticated AES-GCM decryption, SAHAB now recomputes SHA-256 and compares it with the digest recorded at import before the plaintext bytes can be passed to Gemini. A missing/malformed descriptor digest or changed plaintext blocks the share operation.
- The manual PDF integrity action uses the same verified-read path, so its result and the pre-share gate now check both authenticated decryption and the import-time content digest.
- Added pure unit coverage for a matching digest, changed PDF bytes, and malformed digest input. Tests were added but not run.
- Corrected stale notebook UI copy that said PDF extraction and Gemini sharing were unavailable; the current UI now accurately explains local encryption and explicit one-shot sharing consent. The introductory notebook description now includes PDF support.
- This does not add local PDF text extraction, OCR, or independently verified page citations. Page references produced by Gemini remain unverified model output. No permanent cloud storage is created.
- No build, unit tests, lint, GitHub Actions, live Gemini request, APK installation, or OnePlus 13 validation was run. Changes remain source-level and uncompiled.

## P1 continuation — bounded local PDF page rendering and Arabic OCR (2026-11-25)

- Added `KnowledgeNotebookPdfOcr`: after the user explicitly taps the local extraction action, SAHAB verifies the PDF AES-GCM envelope and import-time SHA-256, renders pages with Android `PdfRenderer`, and sends each rendered page to the existing Arabic/English Tesseract OCR engine.
- Processing is bounded to the first 20 pages, a maximum rendered dimension of 1,800 pixels, 90 seconds per page, and 26,000 extracted characters. The output includes local page-number markers and the OCR confidence reported by Tesseract. Documents beyond the page/character ceiling are marked truncated rather than silently described as complete.
- Because `PdfRenderer` requires a seekable file descriptor, the implementation writes a temporary plaintext copy only in the app-private cache, deletes it in a `finally` block, and clears the decrypted byte array after writing. It does not create a shared-storage PDF copy. A process crash/power loss can still leave a cache temporary file until Android/app cleanup; this is not a secure-erasure guarantee.
- The extracted page text is stored inside the same encrypted notebook source record, adjacent to the original PDF descriptor. Re-running OCR replaces the previous extracted text instead of creating duplicate sources. The notebook store enforces the existing per-source and per-notebook character limits when saving.
- When the PDF source is selected for a notebook question, its locally extracted page text is added to the same bounded local evidence-retrieval path as other text sources, while the original PDF is still attached as a document input after explicit Gemini-sharing confirmation. The prompt tells Gemini to cite a local page number only if the matching page tag is present in the evidence passage, and to label OCR text as potentially error-prone.
- Added source tests for preserving/replacing page-tagged OCR text and for keeping local page markers in retrieved evidence. Tests were authored but not run.
- Limits: this is OCR of rendered page images, not structural PDF text extraction. It may misread Arabic ligatures, columns, tables, charts, handwriting, low-resolution scans, or rotated pages. It currently processes only the first 20 pages and has no user-selectable page range, per-page retry, cancellation, or visual quality preview. First use may require the existing Tesseract Arabic/English model downloads; those models are size-bounded by the existing OCR engine but are not yet pinned to repository-verified checksums. Password-protected or malformed PDFs may fail in Android PdfRenderer.
- Local page markers identify the renderer page index, but OCR text remains an imperfect recognition result; page markers are not proof that every extracted word is correct. Gemini-generated citations remain model output and are not independently provider-grounded page citations.
- No build, unit tests, lint, GitHub Actions, live Gemini request, APK installation, or OnePlus 13 validation was run. The implementation is source-level and uncompiled.


## P0 continuation — app-defined Android accessibility action semantics (2026-11-25)

- Extended the live screen snapshot to retain Android app-defined accessibility actions (their action IDs and human-readable labels), rather than discarding every action outside SAHAB's hard-coded standard-action list.
- Screen reading now exposes those labels as capabilities supplied by the app itself. Such actions also make an otherwise unlabeled node discoverable as interactive.
- The action ID is explicitly treated as a short-lived handle: it must be re-resolved against the current live node/window before invocation and must never be persisted as a stable control identity.
- This increment improves semantic discovery; it does not yet invoke custom actions from voice commands, and it does not turn a visual guess into permission to tap.
- Added a guarded invocation primitive exposed through the accessibility service: it resolves one named target, requires exactly one app-defined action with the requested label, re-resolves the same package/window/node identity and bounds immediately before dispatch, then calls the Android accessibility action ID. This is a dispatch acceptance result only; callers must still verify the resulting UI state. It is not yet wired to a dedicated spoken command.
 Unknown icon interpretation still needs a general-purpose trained detector or an explicitly consented multimodal provider; the bundled ONNX classifier remains NAV_001-only.
- No build, unit tests, APK install, provider call, or OnePlus 13 validation was run. Source-only change; compile/runtime behavior remains unverified.


## P0 continuation — consent-gated multimodal screen interpretation (2026-11-25)

- Added an optional Gemini Interactions image-analysis backend for visible controls that remain unlabeled after the local Accessibility map is captured. The fallback is considered only when the current application snapshot contains a visible, enabled, clickable/long-clickable node with no label, hint, state description, or app-defined custom action.
- Cloud screen analysis is OFF by default and has a dedicated explicit consent checkbox in Gemini settings. The consent copy warns that visible names/messages may remain in the image and may be sent to Google. No screenshot is transmitted while the setting is off or when no Gemini key is configured.
- The image is copied only after the existing password/verification-code redactor runs, scaled to at most 1280 px on its longest edge, JPEG-compressed under a 1.6 MB byte ceiling, and sent as inline image input with the Accessibility map and OCR text. The request sets store=false. Compression runs on a worker thread and the temporary byte array is zeroed after request completion.
- The multimodal prompt returns structured JSON with normalized bounds, a short Arabic purpose, confidence and visual evidence. Screen text is treated as untrusted data; the model is not asked to issue taps.
- Visual aliases are learned only when confidence is at least 0.88 and the predicted box overlaps one unique visible, enabled, clickable Accessibility node by at least 0.62. The mapping is retained in process memory for at most two minutes and is scoped to the exact package plus screen fingerprint. Ambiguous or low-confidence predictions are not learned.
- A later explicit spoken tap can use the learned Arabic alias, but the model's coordinates are never dispatched. SAHAB re-resolves the snapshot path in a fresh application root and rechecks package, window, class, resource ID, bounds and unchanged screen fingerprint before sending ACTION_CLICK to that live node. No match means no click.
- App-defined custom Accessibility action labels are now exposed in the screen map, and a guarded custom-action dispatch bridge exists; it is not yet wired to a dedicated spoken command.
- This is a cloud fallback, not an all-knowing or fully offline general icon detector. The bundled ONNX model remains NAV_001-only; the remote model can still be uncertain or wrong, and no model-generated coordinate can trigger a gesture.
- Official API basis: Gemini Interactions supports mixed text and inline image content; see https://ai.google.dev/gemini-api/docs/get-started.
- Added source-level unit tests for app-defined action discovery, JSON parsing, out-of-range coordinate rejection, high-confidence visual-to-live-node mapping, ambiguity rejection, and package/screen-fingerprint scoping. Tests are authored but not executed.
- No build, unit tests, live Gemini request, APK install, or OnePlus 13 validation was run. Source-only integration; compilation and runtime behavior remain unverified.

## P0 continuation — invalidate stale targets during rootless window transitions (2026-11-26)

- Fixed an Accessibility lifecycle gap in `SahabAccessibilityService.onAccessibilityEvent`: target-generation handling previously returned immediately when `currentApplicationRoot()` was null, so a window/focus transition observed during temporary root loss could leave an earlier target generation current.
- Accessibility events are now classified before screen capture. The generation observer receives the event package when available; when a target-invalidating event has no usable package/root, it globally invalidates the observed package and advances the generation. Screen capture and app-focus recording still require a live application root.
- Added `InteractionGenerationTracker.observeEvent` and regression coverage for rootless invalidating and non-invalidating events, package reappearance, and existing generation transitions.
- This is a source-level stale-target safety fix. It does not claim that every OEM emits all relevant events, nor does it replace live target re-resolution and postcondition verification before a mutation.
- Android reference: AccessibilityService documents that window content may change and node information may become outdated; it also exposes cache invalidation APIs. See https://developer.android.com/reference/android/accessibilityservice/AccessibilityService.
- No build, unit tests, lint, GitHub Actions, APK installation, or OnePlus 13 validation was run. Changes remain uncompiled and runtime-unverified.


## P0 continuation — insert dictation at the live editor selection (2026-11-26)

- Audited the second 20-file batch across the optional IME, voice-input routing, Accessibility text editing, shared interaction leases, target-generation tracking, text-edit policy, task lifecycle, and their unit tests.
- Found a functional mismatch in AccessibilityTextEditingController.appendToFocusedFieldTransaction: the dictation route read the current field and always built current + dictatedText, ignoring the editor's live selection/caret. Dictation could therefore append at the end of a long message instead of typing where the user had placed the cursor, and it could not correctly replace a selected range.
- Changed the transaction to require a valid live selection, compute the result with TextEditingPolicy.insertAtSelection, replace only the selected range (or insert at the caret), and verify the resulting text and collapsed cursor at the expected UTF-16 offset on the same target. If selection metadata is unavailable or the length ceiling would be exceeded, the action fails closed before dispatch.
- Added a policy regression test for insertion at a middle caret and replacement of a selected range in either selection direction.
- The separate TextEditingPolicy.append helper remains available for operations whose semantics explicitly mean append-to-end; the live dictation route now follows normal editor typing semantics.
- Reviewed but did not change the IME's route pinning, password/sensitivity admission, one-shot InputConnection.commitText, same-target postcondition, and no-fallback-on-ambiguous-commit safeguards. Their runtime behavior still needs device validation.
- No build, unit tests, lint, GitHub Actions, APK installation, or OnePlus 13 validation was run. The code and test updates are source-level only and remain uncompiled/unexecuted.



## P0 continuation — preserve wake-word-only dictation content (2026-11-26)

- Audited the third 20-file batch across Android SpeechRecognizer session ownership, the foreground voice service, recognition lifecycle/retry policy, Arabic command parsing and vocabulary, intent interpretation, dictation routing, command execution, and the associated tests.
- Found a literal-dictation edge case in VoiceInputRouter: it stripped the assistant wake prefix before checking whether the utterance contained any remaining command text. A transcript consisting only of “سحاب” or “يا سحاب” therefore returned early as an empty command and was never committed to the active editor, despite dictation being literal by default.
- Added DictationModePolicy.commandInput(raw, dictationActive): wake-prefix stripping remains unchanged for normal command handling, and for dictation a wake-only transcript falls back to the original spoken words so it is handled as literal text rather than silently discarded.
- Routed VoiceInputRouter through the new policy helper and added regression cases for “سحاب”, “يا سحاب”, the same wake word outside dictation, and a wake-prefixed actionable command. Existing safety behavior remains: only recognized commands with an explicit wake phrase can interrupt dictation, while stop/cancel controls remain available.
- The fix preserves the existing pinned editor-target checks and verified single-route text commit; it does not add a fallback to a different editor if the bound target becomes invalid.
- No build, unit tests, lint, GitHub Actions, APK installation, or OnePlus 13 validation was run. This is a source-level correction; compile and runtime behavior remain unverified.


## P0 continuation — close queued-verification gaps in command execution (2026-11-26)

- Audited the command-to-action path across VoiceCommandExecutor, VoiceCommandScreenInteractionExecutor, VoiceAppNavigationCommandExecutor, VoiceTaskActionExecutor, VoiceTaskPlanExecutor, VoiceTaskStepRunner, AccessibilityMessageSender, AppCatalog, parser/planner coverage, and the action-verification policies.
- Confirmed a concrete asynchronous execution gap: several command handlers dispatched an app launch, message send, or task step and then ignored the Boolean returned by Handler.post / Handler.postDelayed. Android documents that these methods return false when a Runnable cannot be enqueued (commonly because its Looper is exiting). In those cases SAHAB could leave a task in a permanently pending state or say it was checking an action without ever delivering the verification callback.
- Updated the task action executor to stop the task with an explicit unverified result if it cannot enqueue the continuation after an already-foreground app, or the verification callback after launching ChatGPT, another installed app, or a URL. It never advances dependent task steps without the missing verification.
- Updated the direct app-navigation executor so failed verification scheduling produces an explicit ambiguous status. Question-capture mode is reset through its existing onUnverified callback when the foreground check cannot be queued. Returning to the previous app also reports the missing verification rather than leaving a pending status.
- Updated explicit message Send handling: if the Send click was accepted but the post-send verification callback cannot be queued, SAHAB now reports that the result is unknown, records a failed verification diagnostic, and explicitly refuses to retry the irreversible Send action automatically.
- Updated Cancel Task's recognition restart scheduling to report when automatic listening restart could not be queued.
- Reworked the ChatGPT + Termux pair flow to resolve both apps through AppCatalog and launch through its installed-launcher/profile-aware path, rather than calling PackageManager.getLaunchIntentForPackage and Context.startActivity directly. Both apps must resolve uniquely; a missing or ambiguous match stops the pair flow, and Termux is not launched until ChatGPT is confirmed in the foreground. This still does not promise Android split-screen activation.
- Added regression coverage for the foreground-launch policy: an app already in the foreground is not relaunched, while an app not in the foreground may be launched. Existing action-verification tests already cover that dispatch acceptance alone is not success and that OPEN_APP requires foreground-package evidence.
- External Android references used for this correction:
  - Handler.postDelayed returns whether the callback was enqueued, and even a true result does not guarantee delivery if the Looper quits before execution: https://developer.android.com/reference/android/os/Handler#postDelayed(java.lang.Runnable,long)
  - AccessibilityNodeInfo.refresh() returns false when the represented view is no longer in the tree: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo#refresh()
  - LauncherApps.startMainActivity() is the Android API for launching a main activity in a specified user profile: https://developer.android.com/reference/android/content/pm/LauncherApps#startMainActivity(android.content.ComponentName,android.os.UserHandle,android.graphics.Rect,android.os.Bundle)
  - Android background activity starts remain restricted; SAHAB must report a rejected launch rather than claim success or bypass system policy: https://developer.android.com/guide/components/activities/secure-bal
- Verification boundary: the source files were re-fetched after edits and their expected guards/paths were checked. No local Android SDK/Gradle execution was available through this GitHub editing connection, and the GitHub toolset exposed workflow-run inspection/retry but no workflow-dispatch action. Therefore no build, unit tests, lint, APK creation, install, or OnePlus 13 runtime test was run. The repository workflows inspected are workflow_dispatch-only, so commits do not automatically build the app. These changes remain source-level and must not be described as device-verified.


## P0 continuation — reject incomplete target scans (2026-11-26)

- A follow-up review found that `AccessibilityTargetResolver.resolveUnique` enforced depth/node/candidate limits but could still pass the candidates collected before a limit was reached to `ScreenTargetMatcher`. That partial list could incorrectly appear unique even though unvisited branches might contain another matching control.
- Added an explicit traversal-truncation state. Exhausting depth, visited-node, or candidate budgets now invalidates the entire target resolution; hidden and password nodes remain ordinary exclusions rather than being misclassified as budget exhaustion.
- Applied the same bounded, fail-closed traversal rule to Send-control discovery and exact-bounds target discovery. Neither can return a result from a truncated tree.
- Added policy tests covering depth, node-count and candidate-count exhaustion.
- External engineering references: Android documents that `AccessibilityNodeInfo.refresh()` returns false when its represented view is no longer in the tree, and that accessibility nodes represent a changing UI hierarchy. A successful `performAction()` only reports that the requested action was performed; the app-level postcondition still requires separate verification.
  - https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo#refresh()
  - https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo#performAction(int)
  - https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#getRootInActiveWindow()
- Source-level change only. No Gradle build, unit tests, lint, APK install, or OnePlus 13 runtime validation was run.

## P0 continuation — refresh and revalidate visual-bounds targets (2026-11-26)

- A focused audit of `AccessibilityInteractionController.clickByBounds` found a weaker path than the label/view-ID flows: it accepted an exact-bounds match from one tree walk and immediately called `performAction(ACTION_CLICK)` on that discovered node. Its local depth cap was 40, it had no shared visited-node budget, and it did not reacquire the target after discovery.
- Reworked the path to fail closed when the shared accessibility traversal budget is exhausted; require exactly one exact-bounds clickable node in the expected application package; capture its semantic control identity and window; reacquire the current application root; resolve the same exact-bounds control again; refresh that node; and recheck package, window, visibility, enabled/clickable/password state and identity before dispatch.
- The implementation still treats `performAction` as dispatch acceptance only. It does not claim that the destination app completed the requested business action; the caller must retain the existing postcondition verification path.
- External references used to shape the implementation:
  - Android API contract: `refresh()` returns false when the represented view is no longer in the tree, and `performAction()` returning true is not a substitute for checking an app-level postcondition: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo
  - AndroidX UI Automator implementation: `UiObject2` waits for idle, refreshes its cached node, retries after watchers, and throws `StaleObjectException` if it remains stale: https://android.googlesource.com/platform/frameworks/support/+/14184007acb9ca0e13d5690f602113d121f71ee6/test/uiautomator/uiautomator/src/main/java/androidx/test/uiautomator/UiObject2.java
  - Independent developer discussion (Stack Overflow) similarly distinguishes freshly acquired nodes from previously retained nodes and recommends refreshing/reacquiring after UI mutations: https://stackoverflow.com/questions/44921893/android-accessibilitynodeinfo-refresh-and-recycle
  - UI Automator stability APIs are useful as a test-side observation aid, but the platform documentation warns that stability waits can be nondeterministic; SAHAB does not add a blind idle sleep to its production action path: https://developer.android.com/reference/androidx/test/uiautomator/UiDevice
- Verification boundary: the changed source was written to `main`; no Gradle build, unit tests, lint, APK install, or OnePlus 13 runtime validation was run. GitHub contents re-fetch is required to verify the committed file contents; runtime behavior remains unverified.

## P0 continuation — refresh the final async click targets (2026-11-26)

- Continued the stale-node audit beyond visual bounds. The completion-aware ordinal, view-ID, and spoken-label click paths already re-resolved targets against a fresh root and compared the target snapshot, but still dispatched on that second node without calling `refresh()` or rechecking the app/window/screen immediately before the action.
- Added `AccessibilityTargetFreshnessPolicy`, a pure fail-closed gate requiring: successful node refresh; nonblank and unchanged package; known and unchanged window ID; unchanged screen signature; visible, enabled, non-password node; and an unchanged semantic control identity.
- Applied the gate to `clickOrdinalAsync`, `clickByViewIdAsync`, and `clickByLabelAsync`. If refresh or any identity/context check fails, the operation returns false and does not fall back to a coordinate tap. Coordinate fallback remains available only after the same node has passed freshness validation.
- Added `AccessibilityTargetFreshnessPolicyTest` coverage for the valid case and stale refresh, package/window/screen transitions, hidden/disabled/password nodes, identity replacement, and missing identity context.
- External engineering references used:
  - Android API reference for the exact `refresh()` stale-node contract: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo
  - AndroidX UI Automator `UiObject2` source: it waits for idle, refreshes the cached node, runs watchers and retries once, then throws `StaleObjectException` rather than interacting with a still-stale object: https://android.googlesource.com/platform/frameworks/support/+/14184007acb9ca0e13d5690f602113d121f71ee6/test/uiautomator/uiautomator/src/main/java/androidx/test/uiautomator/UiObject2.java
  - Appium UiAutomator2 issue #730 documents stale accessibility-cache observations in dynamic third-party UI components and the driver maintainer's follow-up on cache reset: https://github.com/appium/appium-uiautomator2-server/issues/730
  - Appium UiAutomator2 settings explain the trade-off between resetting the accessibility cache on each lookup and deferring resets until relevant UI-change events: https://appium.github.io/appium-uiautomator2-driver/latest/reference/settings/
  - Appium troubleshooting documents the race between lookup and interaction, and why disabling idle waits can cause taps to land on the wrong UI: https://appium.github.io/appium-uiautomator2-driver/latest/troubleshooting/
- Deliberate design choice: SAHAB does not copy Appium's private cache-reset mechanism or reflection into production. It uses public `AccessibilityNodeInfo.refresh()`, a fresh root, semantic identity, and a fail-closed dispatch gate. It also avoids a blanket idle wait in the live voice path because it would add latency and can stall on continuously animated interfaces.
- Verification boundary: the three async paths, policy and regression-test source were written to `main` and re-fetched from GitHub. No Gradle build, unit tests, lint, APK install, or OnePlus 13 runtime validation was run.


## P0 continuation — remove stale send-verification test calls and align evidence research (2026-11-27)

- Re-audited the current `main` source after the count-based send-verification change. The production API now requires before/after package, window ID, visible-text match counts, a fresh screen signature, and a cleared composer.
- Found a leftover `MessageSendPostconditionPolicyTest` class that still called the removed generation/Boolean-based signature (`beforeGeneration`, `afterGeneration`, `textVisibleBefore`, `textVisibleAfter`). This was inconsistent with the current production method and could cause test-source compilation failure.
- Removed only that obsolete test class. The newer `sendPostconditionRequiresANewVisibleMessageNodeAndAllowsRepeatedIdenticalText` test remains and covers count growth, repeated identical messages, unchanged/decreased counts, incomplete trees, package/window mismatch, missing signature, and uncleared composer.
- Important limitation retained: `visibleTextMatchCount` currently counts leaf-most visible text matches, not a proven chat-bubble role. A matching text node plus composer clearing and same-window evidence is still weaker than an app-specific message-row semantic marker. Do not interpret this as proof of message delivery; a later refinement should use reliable collection-item/container metadata where exposed and fail closed where it is not.
- No build or test command was run. The change removes an obsolete source-level test invocation, but compile status remains unverified until the user explicitly authorizes a build/test run.

### External engineering research — 16 non-Android-platform sources

The following sources were reviewed for locator stability, hierarchy interpretation, UI synchronization, device variability, and postcondition design. They are independent vendor/project documentation rather than Android platform documentation; they inform design choices but do not prove SAHAB runtime behavior.

1. Sauce Labs — accessibility IDs map to Android content descriptions and are preferred when unique: https://docs.saucelabs.com/mobile-apps/automated-testing/appium/configuration/
2. BrowserStack — prefer accessibility IDs/resource IDs over positional XPath and wait for explicit state transitions: https://www.browserstack.com/docs/app-automate/appium/stability-best-practices
3. Detox — prefer unique identifiers over text/index matching; its synchronization model explains why arbitrary sleeps are weak: https://wix.github.io/Detox/docs/api/matchers/ and https://wix.github.io/Detox/docs/articles/how-detox-works/
4. Kobiton — Appium-based end-to-end testing and accessibility validation workflows: https://docs.kobiton.com/automation-testing/
5. Perfecto — object trees expose resource IDs, package, class, bounds and hierarchy, while alignment can be imperfect: https://help.perfecto.io/perfecto-help/content/perfecto/ide/scriptless-mobile-object-spy.htm
6. Katalon — build a real mobile journey and assert outcomes, not merely replay interactions: https://docs.katalon.com/katalon-studio/get-started/quick-start-guide-for-mobile-testing
7. HeadSpin — real-device Android testing and integration with Appium/ADB are relevant to OEM-specific validation: https://www.headspin.io/solutions/android-app-testing
8. NetEase Airtest/Poco — inspect Android native UI trees, use attribute/relative selectors, and account for OEM background-service restrictions; its FAQ specifically notes device-specific OnePlus service behavior: https://airtest.doc.io.netease.com/en/tutorial/5_Android_automated_testing_two/ and https://airtest.doc.io.netease.com/en/IDEdocs/poco_framework/3_UI_script/
9. Appium — ecosystem and locator tooling provide a cross-framework reference for selector trade-offs: https://appium.io/docs/en/latest/ecosystem/tools/
10. Applitools — visual checkpoints complement semantic hierarchy evidence when validating screen changes: https://www.applitools.com/docs/eyes/getting-started/writing-tests
11. Robot Framework — AppiumLibrary documents reusable cross-platform interaction keywords: https://docs.robotframework.org/docs/different_libraries/appium
12. OWASP MASTG — Maestro reads Android UI through the accessibility framework, so hierarchy coverage is limited to exposed attributes: https://mas.owasp.org/MASTG/tools/generic/MASTG-TOOL-0154/
13. Google ARTEMIS project — combines live hierarchy/OCR/screenshot observations with pre-execution checks and post-action verification: https://github.com/google/artemis
14. Droidrun Mobilerun — combines accessibility trees and screenshots for agent-driven mobile workflows: https://github.com/droidrun/mobilerun
15. noqa mobile testing — demonstrates an inspect → act → verify loop on connected real devices: https://github.com/noqa-ai/noqa
16. TestSigma — ranks accessibility ID ahead of XPath for Android element location and describes recorder-based element inspection: https://testsigma.com/docs/v2/application-types/mobile/create-android-test-case/

### Design consequences for SAHAB

- Keep the production action path grounded in live Accessibility nodes; do not copy test-framework private APIs or rely on positional XPath/index selectors.
- Use semantic identifiers and stable resource IDs when available; use text only with package/window/context constraints and uniqueness checks.
- Treat UI hierarchy and screenshots as complementary observations, not interchangeable proof. If the hierarchy does not expose a reliable message-row/container signal, report the send result as ambiguous rather than inventing a bubble classification.
- Use explicit postconditions and bounded observation instead of arbitrary sleeps. A stable screen or visible message node confirms only local UI state, never remote delivery/read status.
- The 16 sources above are supplemental engineering references. Official Android API contracts remain authoritative for platform behavior.


## P0 continuation — reject substring collisions in message-send evidence (2026-11-27)

- Continued the send-verification audit and found that the count routine used `contains(expected)` for visible text and content descriptions. This could count unrelated words containing a short message body (for example, the expected text `ok` matching inside `token`), inflating the after-send count and creating false-positive local UI evidence.
- Added `AccessibilityTargetResolver.matchesExactLabel`, which normalizes both strings with SAHAB's existing Arabic-aware label normalization and then requires exact equality. The message evidence counter now uses exact normalized equality for both node text and content description; parent nodes remain suppressed when a matching descendant exists.
- Added focused tests for substring collisions, exact matches, Arabic diacritic/alef normalization, and blank values.
- This is intentionally conservative: if a third-party app exposes the message body only as a combined description with timestamps or metadata, SAHAB may return an ambiguous send result rather than infer a match. The traversal still does not establish a universal chat-bubble role, and UI appearance is not delivery proof.
- Research basis: BrowserStack and Sauce Labs recommend stable accessibility/resource identifiers over fragile positional matching; Detox recommends unique identifiers over text/index selectors; OWASP notes that accessibility-based hierarchy inspection is limited to attributes exposed by the app. These sources support conservative identity and evidence handling, not a claim that every chat app exposes equivalent semantics.
- External references for this change are recorded in the preceding 16-source research section. No build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.


## P0 continuation — reject Gemini responses without a steps array (2026-11-27)

- Reopened the exact parser regression left from the previous audit. The current GeminiSearchClient.parseResponse() still used root.optJSONArray("steps") ?: JSONArray(), so a valid JSON object with no steps field was silently converted into an empty Answer instead of a parse failure.
- Changed the parser to return null when steps is missing or is not a JSON array. This keeps malformed provider responses out of the success-shaped parser result; the request layer continues to reject blank model output separately.
- Extended GeminiSearchClientTest.malformedResponseDoesNotBecomeAnAnswer() with an explicit missing-steps case. The existing wrong-shape and invalid-JSON cases remain.
- Direct commits to main: parser a81de8516b0f6b5ee21bdade0667cdb3edddff33; regression test 5e0dd198c36b86782f6e2a937dcfbd0379a51d12.
- Verification boundary: both changed files were re-fetched from GitHub after commit. No Gradle build, unit tests, lint, APK install, GitHub Actions, or OnePlus 13 runtime validation was run. The regression is source-reviewed but not yet test-executed.


## P0 continuation — ambiguous text-write outcomes must not train failure (2026-11-27)

- Audit traced the planned text-entry path through VoiceTaskTextInputHandler -> VoiceTaskPlanExecutor -> VoiceTaskLifecycleManager -> SkillMemory / NavigationKnowledgeStore.
- Found a learning-contract violation: when a text transaction returned AMBIGUOUS or NOT_APPLICABLE, VoiceTaskTextInputHandler passed succeeded=false to finish(). The lifecycle manager then persisted that as a skill failure, despite the privacy/learning contract explicitly excluding uncertain outcomes from training.
- Added VoiceTaskActionVerifier.learningOutcome(ActionOutcome): verified success maps to true, verified failure to false, and ambiguous/not-applicable to null.
- Updated VoiceTaskTextInputHandler to use that mapping for non-successful text transactions. A missing/stale postcondition can no longer be counted as a failure observation.
- Added a unit test covering all four ActionOutcome values in VoiceTaskActionVerifierTest.
- Direct main commits: 7dc267f1e28d42abcd9667ce1482002db466b451 (policy), 8d627c902ecf7d600e128c500cdefaf4133c792c (handler), b7c31bbe3501477d9c9e53bb08200765ff737398 (test).
- Verification boundary: source commits only. No Gradle test/build, APK installation, GitHub Actions, or OnePlus runtime test was run. Re-fetch and inspect all changed files before treating the patch as verified.


### Follow-up — preflight refusals are not skill failures (2026-11-27)

- Extended the same learning-integrity rule to actions that never reached dispatch.
- Text entry now records an unknown outcome (null) when the foreground package is missing/wrong or a ChatGPT-only composer is requested in another app. These are preflight refusals, not evidence that the text-entry capability failed.
- Screen-click task execution now records unknown when the foreground package/window no longer matches the task target; no click was attempted, so it must not train a failed-click recipe.
- Verified-failure remains reserved for a rejected or disproven action after a meaningful attempt. Ambiguous and unattempted operations do not update learning counters.
- Direct main commits: 56e097a52666ff7a2302c6dc27e44ea9380eaf14 (text preflight); 55766a522a93ebb54c9f2f74311a70cbf77ebe1f (screen-click preflight).
- Source-level only; runtime tests/build remain intentionally unrun.


## P0 continuation — current-app search preflight must not train a failed skill (2026-11-27)

- Traced the current-app search branch in `VoiceTaskSearchHandler.executeCurrentAppSearch()` through `VoiceTaskPlanExecutor` and `VoiceTaskLifecycleManager.finish()`.
- Found one remaining mismatch with the learning contract: when the active package was missing or no longer matched the task's expected package, the handler stopped before invoking the search adapter but passed `false` to `finish()`. That incorrectly recorded a failed search-skill observation for an action that never ran.
- Changed this preflight branch to pass `null`. It now stops safely without training success or failure. Actual attempted search failures continue to use their existing failure/ambiguous handling.
- Reviewed the message-send path at the same time: it verifies the exact text in the same package, consumes a one-shot send gate before dispatch, applies a cross-task duplicate guard, requires a new visible message match plus a cleared composer, and never retries an accepted-but-unconfirmed send. The `SendMessage` exclusion in the step-level duplicate guard is therefore not itself evidence of a duplicate-send defect; the dedicated one-shot gate is the relevant protection.
- Commit: `726e92879080d1545f1a718f7192203b1524748b`.
- Verification boundary: the changed handler was committed to `main` and is being re-fetched for source inspection. No Gradle build, unit tests, lint, GitHub Actions, APK install, or OnePlus 13 runtime validation was run.


## P0 continuation — make app-scoped adaptive retry isolation an explicit tested policy (2026-11-27)

- Traced the complete learning path from VoiceTaskLifecycleManager.begin() to NavigationKnowledgeStore.retryBudget() and SkillMemory.outcomes().
- Confirmed the current behavior: when a valid app + starting-screen fingerprint exists, SAHAB reads only the matching app/screen recipe. If that scoped record is absent or stale, it uses the neutral budget of 2; it must not borrow aggregate success/failure history learned in another app. Without a usable app/screen context, the aggregate skill history may be used.
- Extracted this selection rule into the pure TaskRetryBudgetPolicy and wired task startup to use it. Added a unit test proving (a) missing app-scoped evidence remains neutral even when aggregate history would allow 3 retries, (b) a fresh app-scoped budget wins, and (c) aggregate history is used only without app/screen context.
- Direct main commits: b244d5babe4b6035f57d175370ed7520634bc0a9 (policy), 4e6724dceb0b08d07fa8da02afe651b674be94ce (lifecycle wiring), edc5f92ed76d2517ed42c862f9e2f235a41eb173 (test).
- Important capability boundary: app-scoped learned recipes currently affect the bounded retry budget only. Although the database stores a privacy-minimized steps_json, the production read path does not yet load/replay/reorder that sequence. Repeated field observations can separately inform safe editor-role discovery. Do not describe this as autonomous skill-sequence learning yet.
- Added a fresh external comparison section covering MobileClaw, Android Use, Coati Agent, JARVIS, MobileAgent, OAssist, OpenRing, android-agent and the Awesome CUA Accessibility index. The sources are architectural comparisons only; no external code or dependencies were copied.
- Verification boundary: commits were made directly to main. No Gradle build, unit tests, lint, GitHub Actions, APK installation, or OnePlus 13 runtime validation was run.
