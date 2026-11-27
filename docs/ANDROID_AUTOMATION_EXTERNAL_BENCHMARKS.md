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


## 7. Additional independent and community references reviewed (2026-11-27)

These sources supplement the 16 engineering references above. They are not Android platform specifications. Forum posts and vendor-authored comparisons are treated as field observations or hypotheses, not normative API contracts.

| Site / source | Relevant observation | How SAHAB uses it |
|---|---|---|
| Stack Overflow — AccessibilityNodeInfo refresh/recycle discussion: https://stackoverflow.com/questions/44921893/android-accessibilitynodeinfo-refresh-and-recycle | Explains why nodes obtained before UI mutations should be refreshed or reacquired, and cautions against retaining/recycling pooled node references carelessly. | Supports the existing fresh-root + refresh + identity validation pattern; API behavior still follows Android contracts. |
| Stack Overflow — popup/window hierarchy: https://stackoverflow.com/questions/78994459/how-to-access-elements-in-popup-using-accesssibility-service-in-android | Shows practical reports of popup/window event timing and the need to inspect current windows after transitions. | Keep window identity and fresh-root checks; do not assume one root covers every overlay. |
| Reddit r/androiddev — phonedriver field report: https://www.reddit.com/r/androiddev/comments/1y6akz3/reading_androids_ui_tree_in_13ms_via_app_process/ | Reports large timing differences between persistent UiAutomation and repeated shell dumps, plus stale-tree and OEM-specific caveats. Measurements are author-reported and device-limited. | Consider as a QA/diagnostic benchmark only; do not replace SAHAB's in-app AccessibilityService with an ADB-shell architecture. |
| SourceForge — GKD mirror: https://sourceforge.net/projects/gkd.mirror/ | Describes a Kotlin Accessibility-based rule/tap automation application and its GPL-3.0 licensing. | Use as a behavior and licensing reference; do not copy code or introduce GPL obligations without a separate license review. |
| Auto.js community documentation: https://www.autojs.cc/docs/en/v8/ui.html.htm | Describes UI construction and Android View/Widget relationships in the Auto.js ecosystem. | Useful for understanding script ergonomics; not a production Android Accessibility API contract. |
| Airtest documentation: https://airtest.readthedocs.io/en/latest/ | Documents image-based automation, simulated input, assertions and reporting across apps/devices. | Reinforces using visual evidence as a complementary locator and explicit assertions as postconditions. |
| Droidline project site: https://droidline.dev/ | Describes an accessibility-service phone-control design and publishes author-run timing comparisons against ADB/UIAutomator/Appium. | Useful architectural and performance comparison; results are not independently reproduced and are not an in-app SAHAB benchmark. |
| Assembly Line project index: https://assemblyline.org/software/knifelemon/droidline | Provides an independent project summary and notes the project's early maturity. | Use as secondary project-discovery context, not as evidence of reliability. |
| Bajins Android automation index: https://www.bajins.com/System/Android.html | Curates projects including uiautomator2, Shizuku, Smart AutoClicker, Droidline and Auto.js forks. | Discovery index for candidate repositories; each project still requires direct source, activity and license inspection. |
| iEasyClick engineering comparison: https://blog.ieasyclick.net/en/blog/android-automation-script-tool-comparison/ | Compares Accessibility, ADB, image recognition and HID-based automation, noting differing privilege and robustness trade-offs. | Helps keep interaction backends explicit rather than pretending one route works for every app. |
| iEasyTest engineering comparison: https://www.ieasytest.com/en/blog/android-automation-script-tool-comparison/ | Contrasts script engines, test frameworks and device automation, including maintenance and OEM background constraints. | Treats OEM behavior as a validation matrix item, not as a universal claim about every device. |
| DEV Community — mobile crowd testing: https://dev.to/ovulab/20-ai-testers-20-phones-5-put-your-app-through-a-crowd-test-13dc | Describes multi-device, multi-persona testing as a way to expose device and locale-specific UI defects. | Supports the planned device/locale test matrix; does not replace real OnePlus validation. |

### Research quality rule

At least 15 non-platform external sources are now catalogued across the two sections above. Source diversity does not equal source authority: platform contracts govern Android API behavior; maintained project code informs implementation patterns; vendor documentation informs testing practices; forums and community posts identify edge cases that must be reproduced before adoption. No dependency or code was copied from these sources as part of this review.


## 8. Fresh community project review — Android agents, Accessibility and OCR (2026-11-27)

The following independent projects and community indexes were reviewed as implementation leads. They are additional to the earlier non-official references; their descriptions are not treated as proof that a technique is safe or reliable on every OEM.

| External source | What it contributes to the comparison | SAHAB design implication |
|---|---|---|
| https://github.com/topics/android-accessibility | Current Kotlin/Java Accessibility project discovery, including Android-Auto-Api and accessibility-oriented tools. | Compare traversal helpers and service lifecycle handling; retain SAHAB's own freshness and package gates. |
| https://github.com/topics/accessibility-service | Broader discovery of Android AccessibilityService implementations, including recently updated projects. | Use as a discovery index only; inspect source and license before adopting anything. |
| https://github.com/gkd-kit/gkd | Rule-driven Accessibility selectors and user-controlled screen tapping. | Study selector specificity and rule explainability; never import third-party rules as trusted app targets. |
| https://github.com/mobile-next/mobile-mcp | Cross-platform native mobile automation exposed as MCP tools. | Compare tool schemas, explicit action boundaries and separation between planning and device execution. |
| https://github.com/kuafuai/andee | Android-first autonomous agent using Accessibility to tap/type across apps. | Compare its end-to-end agent loop, but keep SAHAB's irreversible-action gates and explicit verification. |
| https://github.com/stixez/droid-mcp | Android app/SDK exposing device capabilities to AI clients with on-device approvals. | Study capability scoping and user approval surfaces; avoid broad unrestricted tool access. |
| https://github.com/imoonkey/closepaw | Open-source Android phone-use agent built around Accessibility and local-device control. | Compare lifecycle, local execution and task orchestration patterns. |
| https://github.com/SysAdminDoc/OpenTasker | Local-first Android automation with readable rules and permission boundaries. | Reinforces deterministic local rules and visible permission gates as a complement to model planning. |
| https://github.com/keymapperorg/KeyMapper | Accessibility-based input remapping and Android event handling. | Review event ownership and conflicts with keyboard/navigation input; do not assume key remapping equals semantic app control. |
| https://github.com/suzyeth/gridbot | OCR-driven black-box Android automation with screenshot, OCR, state graph and coordinate input. | Compare OCR-to-state mapping and explicit screen-state graphs; coordinate actions still need fresh geometry and postconditions. |
| https://github.com/AirtestProject/Airtest | Image-based automation with assertions, reports and device-farm execution; Poco adds hierarchy-based inspection. | Treat visual matching as a fallback signal and keep assertions/reporting independent of action dispatch. |
| https://github.com/hamibot/hamibot | No-root Android automation ecosystem with scriptable workflows. | Compare script ergonomics and Accessibility primitives; no direct code import. |
| https://github.com/KnifeLemon/Droidline | Accessibility-based phone automation exposed to Python, Node, CLI, HTTP and agent clients. | Compare remote-control boundaries and asynchronous action acknowledgement; SAHAB remains a local Android assistant. |
| https://github.com/root-intruder/awesome-android-app-automation | Comparative catalog of UIAutomator, Appium, Espresso and older exploration tools, including license and instrumentation notes. | Use as a method-selection matrix, not as a current API compatibility guarantee. |
| https://github.com/krzkawa/awesome-shizuku-website | Curated Shizuku-enabled Android apps and automation projects, including rule engines and JavaScript automation. | Evaluate Shizuku as an optional privileged backend only where its permission model and device support justify it. |
| https://github.com/SA-SUJON/Shizuku-APPS | Additional Shizuku app catalog with automation and system-control examples. | Discover optional integrations; keep Accessibility-only baseline functional without Shizuku. |
| https://github.com/lgg/android-power-user-toolkit | Curated Android power-user tools and automation projects, including ShizukuAutoTask and Easer. | Compare UI-tree inspection and event/condition/action architecture. |

### Cross-project conclusions

1. **Use multiple observation channels, not multiple unverified click channels.** Accessibility semantics should be preferred; OCR can discover text absent from the tree; coordinate gestures must be tied to the same current package/window/screen and verified after dispatch.
2. **Separate planning, permissions, dispatch and postcondition verification.** MCP/agent wrappers make control composable, but a successful tool call or accepted gesture is not proof of the requested app state.
3. **Keep the default execution local and narrow.** Remote control, Shizuku, root and device-farm features are optional architectures, not prerequisites for SAHAB's everyday AccessibilityService path.
4. **Treat project catalogs as leads, not evidence.** Verify maintenance, source code, license, target SDK and OEM behavior before copying patterns or adding dependencies.
5. **Do not import third-party code or dependencies from this review.** This section records architecture research only; no external source code was copied into SAHAB.

The source list now spans more than 15 distinct non-official websites/projects across the research sections. Official Android documentation remains the normative authority for Android API contracts; independent repositories and community reports are used to discover edge cases and implementation patterns that must be validated locally.


## 9. Additional agent-runtime and observation projects (2026-11-27)

This pass adds independently maintained repositories discovered in current community indexes and direct repository pages. Repository descriptions are author-maintained claims; the table records the engineering pattern worth inspecting, not a certification of quality or compatibility.

| Project / site | Publicly described approach | SAHAB comparison target |
|---|---|---|
| https://github.com/Core-Mate/OpenGUI | Android GUI-agent framework that combines screen understanding, planning and app operation. | Compare the observe-plan-act loop and how visual grounding is connected to executable targets. Keep SAHAB's package/window revalidation before every action. |
| https://github.com/agents-io/PokeClaw | On-device Android agent positioning local model inference and phone control. | Compare local inference boundaries and tool execution isolation; do not assume its model/runtime footprint fits SAHAB's device budget. |
| https://github.com/youichi-uda/droidpilot | AccessibilityService-based Android control exposed through a local-network MCP interface. | Compare stable semantic target IDs and local transport security; remote control remains outside SAHAB's default local-only task path. |
| https://github.com/JIEAO-re/Svate | Android agent architecture separating observation, planning, safety, execution and verification, with Accessibility and screenshot paths. | Compare explicit module boundaries, safety checks and telemetry; keep sensitive screen content out of persistent learning. |
| https://github.com/The-Wordlab/Android-UI-Analyser | Structured UI inspection with tracked element IDs and optional OCR/visual grounding. | Study stable per-observation identifiers and resolve IDs against the current screen rather than treating IDs as durable handles. |
| https://github.com/seansong2k/ocr-ui-automation | Small Kotlin experiment combining AccessibilityService, screenshot OCR, state detection and automated interaction. | Compare dual-channel discovery for custom-rendered screens; its small project history means it is a concept reference, not a production dependency. |
| https://github.com/Josh-Reimer/nodetree-demo | Demonstrates live Accessibility tree extraction, window/pane metadata and password-field redaction. | Compare privacy-aware node traversal and multi-window inspection; retain SAHAB's stricter minimization and never persist raw field contents. |
| https://github.com/abysssnare/swarm-cursors-android | Accessibility automation design describing ticket queues, stale-node retry, snapshot diffs, cancellation and password redaction. | Compare queue ownership, cancellation semantics and bounded retry policy; validate every claimed behavior from code/tests before adoption. |
| https://github.com/steve1316/android-cv-automation-library | Android computer-vision automation plumbing using MediaProjection, OCR/template matching and Accessibility gesture dispatch. | Compare visual observation adapters and run lifecycle; require explicit capture consent and keep visual evidence distinct from Accessibility evidence. |
| https://github.com/topics/android-automation | Large community index that surfaced current Android agent and automation projects, including OpenGUI, Droidline and other device-control experiments. | Discovery only; select individual repositories for direct code, license, release and test review before relying on them. |

### Additional engineering conclusions

- **Observation IDs are ephemeral.** A stable ID in an analyzer response is useful only within a versioned screen snapshot; resolve it again before dispatch and reject it after package/window/screen changes.
- **A multi-channel observer is not permission to issue multi-channel actions blindly.** Accessibility, OCR and screenshots can corroborate target discovery, but the action adapter still needs one explicit target identity and a verified postcondition.
- **Cancellation belongs to the task owner.** Delayed retries must check task generation before mutating state; a cancelled or superseded task must not resume.
- **Sensitive data minimization is a first-class design feature.** Password redaction in external demos reinforces SAHAB's existing rule to persist hashes/categories rather than raw text, transcripts or screenshots.
- **No external implementation or dependency was copied or added in this pass.** These sources expand the comparison set; license, maintenance, API compatibility and device behavior require separate review before any reuse.

The benchmark now includes well over 15 non-official sites and repositories across its sections. The added projects are a research set, not a claim that SAHAB is functionally equivalent to them.

## 10. Fresh mobile-agent and skill-learning comparison (2026-11-27)

This review adds current open-source Android agents and a community-maintained comparison index. Project claims below come from public repository descriptions and are leads for source inspection, not proof of production reliability.

| External project / site | Publicly described engineering pattern | SAHAB lesson to validate |
|---|---|---|
| https://github.com/kevinmetten/metten.ai | MobileClaw Android agent runtime combining Accessibility, screenshots, skill routing, task workspaces and an observe/reason/act/verify loop. | Compare skill routing and bounded observations; retain SAHAB's local permission and target gates. |
| https://github.com/j0taaa/android-use | Native on-device agent with unique per-snapshot element references, target revalidation, sequential service ownership, budgets, pause/stop states and an action journal. | Compare ephemeral node handles, task cancellation, append-only action records and bounded execution budgets. |
| https://github.com/coati-os/coati-agent | Android agent describing per-app manuals learned from verified observations and host-side completion checks. | Compare verified per-app memory and explicit completion checks; do not persist raw user content or trust unverified completion claims. |
| https://github.com/ansaribilal14/jarvis | Local-first phone agent with observe-plan-act-verify, adaptive replanning and a skill builder with wait-for-element and per-action verification. | Compare skill authoring and recovery boundaries; learned workflows must be tested before promotion and every step must re-resolve its target. |
| https://github.com/Bilal140202/MobileAgent | Kotlin-native agent using Accessibility snapshots, structured actions and a repeated observe/act loop. | Compare typed action schemas and perception/dispatch separation; add no generic model action without strict validation. |
| https://github.com/outsidepro-arts/OAssist | Kotlin/Compose assistant with tool tiers, Accessibility, optional Shizuku/root, MCP, encrypted secrets and category-based approval gates. | Compare permission tiers and approval persistence; privileged actions must remain opt-in and independently scoped. |
| https://github.com/cAN586/openring | Kotlin local RPA engine combining Accessibility parsing, action executor, intent router, script engine, scheduler, agent tools and local model adapter. | Compare deterministic workflow execution and scheduler ownership; cancel asynchronous work with its task generation. |
| https://github.com/Fox-Islam/android-agent | Accessibility-based phone agent with semantic screen reading, bounded actions and explicit capability limitations for secure screens and permission dialogs. | Document unsupported surfaces honestly; do not claim universal control over FLAG_SECURE, system permission dialogs or locked screens. |
| https://github.com/AwesomeCUA/Awesome-CUA-Accessibility/blob/main/docs/frameworks.md | Community-maintained index of mobile GUI-agent frameworks and research implementations, including AgentProg, AndroTMem, CHOP, MobileRL and SwitchMem. | Use as a discovery map for structured task memory and memory routing; inspect papers, code licenses and evaluation protocols independently. |
| https://github.com/topics/android-automation | Community discovery index with recent Android automation and agent projects, including virtual-screen and Shizuku-backed experiments. | Discovery only; topic presence or update date does not establish maturity, safety or API compatibility. |

### Specific learning-system comparison

1. **A learned record is not yet a learned execution recipe.** SAHAB currently writes a privacy-minimized steps_json with an app/screen-scoped recipe, but the production read path uses fresh success/failure counters to choose a bounded retry budget. It does not yet load and replay or reorder steps_json. Field observations are a separate repeated-observation hint for editor discovery. Keep this distinction explicit in status reporting.
2. **Do not replay old coordinates or node IDs.** Snapshot references reinforce that element handles belong to one observation. A future SAHAB recipe must store semantic action categories and discovery constraints, then resolve a fresh live node before every mutation.
3. **Learning needs a promotion gate.** Verified outcomes, repeated evidence, freshness windows and app/screen scoping are safer than treating one successful gesture as a reusable skill. Failed, ambiguous, skipped and cancelled actions must not be mixed into one negative label.
4. **Task ownership is part of correctness.** Pause, stop, cancellation, action budgets and append-only journals are execution invariants, not UI conveniences.
5. **Unsupported surfaces must stay explicit.** Secure windows, permission prompts, lock-screen restrictions and OEM background limits cannot be generalized from one project's README to every Android device.

No third-party source code, model weights, scripts or dependencies were copied into SAHAB in this review. License and maintenance review remains mandatory before reuse.
