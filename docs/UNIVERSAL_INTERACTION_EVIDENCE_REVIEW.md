# Universal Interaction Engine — Evidence Review

Date: 2026-11-28
Branch: main

## Scope

This review examines the boundary between Android action dispatch, platform gesture completion, and proof that the user's requested postcondition occurred.

Files inspected:
- `SahabAccessibilityService.kt`
- `AccessibilityInteractionController.kt`
- `AccessibilityActionVerifier.kt`
- `VoiceTaskActionVerifier.kt`
- `ActionPostconditionContractPolicy.kt`
- `SahabBrain.kt`
- `ActionPostconditionContractPolicyTest.kt`
- `VoiceTaskActionVerifierTest.kt`

## Confirmed architecture

SAHAB already distinguishes:
1. Dispatch acceptance.
2. Gesture completion where Android supplies a completion callback.
3. Fresh postcondition evidence.
4. Verified success, verified failure, and ambiguous outcomes.

The action evidence contract deliberately rejects generic screen-change evidence for actions that require action-specific proof:
- WRITE / REPLACE / APPEND / INSERT → focused text.
- COPY → clipboard.
- SEARCH → search results.
- OPEN_APP → foreground package.
- OPEN_URL → visible URL.
- SEND / SUBMIT → visible screen text.
- CLICK / LONG_PRESS / SELECT / DELETE / FORMAT / UNDO / MEDIA_CONTROL → target state.
- DRAG → element bounds.
- SCROLL → scroll position.
- NAVIGATE → navigation destination.
- CUSTOM_ACTION → custom action state.

This fail-closed design is preferable to treating a changed screen as universal proof.

## Observed verification gap

`SahabAccessibilityService.longPressVerifiedResult` routes through `AccessibilityActionVerifier.verifyAsyncResult`. The interaction controller reacquires and validates the target before dispatch, and reports gesture completion for the coordinate-gesture path. However, the verifier's generic postcondition loop reports `ACCESSIBILITY_SCREEN_CHANGE` as its evidence source.

The contract for `LONG_PRESS` requires `TARGET_STATE`, and the contract tests explicitly reject generic screen-change evidence. Therefore a generic screen change cannot verify a long press. For the direct `ACTION_LONG_CLICK` path, the boolean is an action acknowledgement, not proof of the resulting target state.

This is a verification coverage gap, not evidence that the long-press action itself failed. Do not relabel screen-change evidence as TARGET_STATE.

## Safe next implementation

Introduce an action-specific long-press postcondition observer only when it can prove one of:
- the same target node is now selected/expanded/checked in a fresh tree; or
- a new contextual action surface is visible and attributable to that target in the same app/window context.

If neither is observable, keep the result AMBIGUOUS. Never automatically replay a long press after an ambiguous result.

For every implementation:
- capture target identity and pre-action state;
- reacquire the target from a fresh application root;
- validate package, window, generation, visibility, enabled state, and target identity;
- compare action-specific state rather than a generic fingerprint;
- require stable observations;
- return AMBIGUOUS when the app exposes no reliable postcondition;
- add pure policy tests plus service/controller tests;
- do not store screen text or private payloads in diagnostics.

## External research index

These independent projects and practitioner resources are references for design comparison, not code to copy. Inspect licenses, maintenance status, platform scope, and privacy implications before adapting anything.

### Mobile agents and Android automation projects

1. Google ARTEMIS — https://github.com/google/artemis
2. Coati Agent — https://github.com/coati-os/coati-agent
3. MobileUse — https://github.com/MadeAgents/mobile-use
4. Droidrun Mobilerun — https://github.com/droidrun/mobilerun
5. AndroidWorld benchmark — https://github.com/google-research/android_world
6. Android Agent MCP — https://github.com/baiamansama/android-agent-mcp
7. agent-android — https://github.com/squaduplabs/agent-android
8. Android UI Analyser — https://github.com/The-Wordlab/Android-UI-Analyser
9. Svate — https://github.com/JIEAO-re/Svate
10. gridbot — https://github.com/suzyeth/gridbot
11. Tapium — https://github.com/alesav/tapium
12. MobileAgent (native Kotlin) — https://github.com/Bilal140202/MobileAgent
13. Maestro — https://github.com/mobile-dev-inc/maestro
14. Appium UiAutomator2 Driver — https://github.com/appium/appium-uiautomator2-driver
15. Jev Android SDK — https://github.com/dougsong/jev-android
16. Android Testing Skills — https://github.com/skydoves/android-testing-skills
17. Android Showcase — https://github.com/igorwojda/android-showcase
18. OpenRing — https://github.com/SunZhi-Will/OpenRing
19. DroidPilot — https://github.com/youichi-uda/droidpilot
20. Infinum Android Handbook — https://infinum.com/handbook/android

### Practitioner articles and developer communities

21. ProAndroidDev — https://proandroiddev.com/
22. Droidcon — https://www.droidcon.com/
23. CommonsWare — https://commonsware.com/blog/
24. Styling Android — https://stylingandroid.com/
25. TechYourChance — https://techyourchance.com/
26. Kotlin Weekly — https://kotlinweekly.net/
27. Android Weekly — https://androidweekly.net/
28. Manuel Vivo — https://manuelvivo.dev/
29. Carrion.dev — https://carrion.dev/en/
30. Future Studio — https://futurestud.io/

## Research-derived design rules

- Prefer live accessibility-tree identity over stale coordinates; use OCR/pixels as a guarded fallback.
- Reacquire nodes after window or screen transitions; AccessibilityNodeInfo may become stale.
- Treat dispatch acceptance and goal completion as separate facts.
- Use explicit postconditions and bounded waits instead of fixed sleeps.
- Keep a visible distinction between verified completion and unverified/ambiguous completion.
- Learn only from verified outcomes; ambiguous outcomes must not update success/failure learning counters.
- Benchmark multi-step task completion and false-completion rate, not only parser accuracy or action count.

## Validation status

- Repository source and test files inspected.
- Documentation added on `main`.
- No build or test suite was run.
- No claim is made that runtime long-press verification is fixed.
