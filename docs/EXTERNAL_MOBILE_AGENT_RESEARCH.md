# External Mobile-Agent Research for SAHAB

Last reviewed: 2026-11-27

This is a research index for engineering comparison, not a dependency list and not an endorsement. Most entries are independent projects, community discussions, third-party analyses, or research artifacts. Repository activity, license, implementation status, and device compatibility must be rechecked before reuse.

## Android-native assistants and runtimes

1. [Sanna](https://github.com/sannabotdev/sannabotapp) — voice-first Android assistant; compare its app-specific UI learning, background task model, and accessibility execution loop.
2. [MagicPhone](https://github.com/fazakis/magicphone) — Android Accessibility agent; compare task runner, approval gates, app playbooks, and practice mode.
3. [OAssist](https://github.com/outsidepro-arts/OAssist) — Kotlin/Compose assistant with Accessibility, Shizuku/Root and MCP paths; compare privilege boundaries and user approval.
4. [Mika](https://github.com/wangzan101/Mika) — Kotlin on-device Android agent; compare app-operation workflows and UI observation.
5. [AI Assistant for Android](https://github.com/souravanand001/ai-assistant-android) — Kotlin, local ML, MediaPipe and ML Kit; compare on-device inference and privacy boundaries.
6. [Pocket Agent](https://github.com/ManojDevarajulu/PocketAgent) — on-device Android agent; compare action confirmation and blocked sensitive flows.
7. [OpenGUI](https://github.com/Core-Mate/OpenGUI) — screenshot-grounded Android interaction; compare observe-plan-act-verify behavior.
8. [MobileClaw](https://github.com/eggbrid2/mobileClaw) — Kotlin Android agent runtime; inspect app-side orchestration patterns.
9. [Ghost in the Droid](https://github.com/ghost-in-the-droid/android-agent) — real-device agent framework; compare reusable skills and device bridge boundaries.
10. [PhoneClaw](https://github.com/kellyvv/PhoneClaw) — local phone-agent runtime; compare tool isolation and on-device skill execution.

## Mobile GUI-agent frameworks and research implementations

11. [Mobilerun](https://github.com/droidrun/mobilerun) — Android/iOS device automation with UI trees, screenshots, planning and tracing.
12. [Mobile-Agent / GUI-Owl](https://github.com/X-PLUG/MobileAgent) — GUI grounding, planning, action history, and self-evolving trajectory research.
13. [Open-AutoGLM](https://github.com/zai-org/Open-AutoGLM) — visual phone-agent workflow; compare Android and HarmonyOS control abstractions.
14. [Tencent AppAgent](https://github.com/TencentQQGYLab/AppAgent) — exploration-based app interaction and demonstrations.
15. [MobileUse](https://github.com/MadeAgents/mobile-use) — real-device GUI automation and agent workflow.
16. [AutoDroid](https://github.com/MobileLLM/AutoDroid) — Android GUI automation and task-trace research.
17. [Awesome Android Agents](https://github.com/combined-ai/awesome-android-agents) — curated map of phone agents, MCP servers, test harnesses and benchmarks.
18. [Awesome Mobile GUI Agents](https://github.com/dqtz5vpvj9-create/awesome-mobile-gui-agents) — curated agent/paper/benchmark index with methodology notes.

## Community engineering evidence

19. [Stack Overflow: AccessibilityNodeInfo refresh and recycle](https://stackoverflow.com/questions/44921893/android-accessibilitynodeinfo-refresh-and-recycle) — stale-node lifecycle and refreshing after UI mutations.
20. [Stack Overflow: AccessibilityService performAction failures](https://stackoverflow.com/questions/71616697/android-accessibilityservice-performaction-method-not-working) — event timing, root selection and action-loop hazards.
21. [Stack Overflow: popup windows and AccessibilityService](https://stackoverflow.com/questions/78994459/how-to-access-elements-in-popup-using-accesssibility-service-in-android) — window changes, Compose semantics and node discovery.
22. [Reddit: agents controlling a real phone](https://www.reddit.com/r/AgentsOfAI/comments/1x4qf0h/my_agents_now_use_my_phone_like_i_do_claude_code/) — practitioner notes on accessibility-tree-first interaction and screenshot fallback.
23. [Reddit: on-device Android AI agent](https://www.reddit.com/r/AgentsOfAI/comments/1sl4644/built_android_ai_agent_that_operates_all_apps_no/) — real-world app-control constraints and distribution considerations.
24. [Reddit: Pocket Agent discussion](https://www.reddit.com/r/ShowYourProduct/comments/1xwmefd/i_built_pocket_agent_an_opensource_android_ai/) — confirmation gates, local execution and Android 16 installation experience.
25. [DEV: StareBrain AccessibilityService series](https://dev.to/starebrain/building-an-ai-agent-for-android-part-24-accessibilityservice-reading-the-screen-and-h9h) — practical Kotlin service architecture and action dispatch.
26. [DEV: screenshot-based Android agent](https://dev.to/_7e6aad2e724239c05ce6f/running-a-screenshot-based-automation-agent-on-an-android-phone-51lb) — separates visual grounding from Android execution.
27. [DEV: voice agent and AutoX](https://dev.to/22gstudios/i-built-a-voice-agent-for-android-in-a-weekend-heres-what-actually-worked-4akj) — implementation lessons around accessibility, OCR, process boundaries and screenshots.
28. [Medium: ARTEMIS hands-on](https://medium.com/@ishank.iandroid/google-artemis-hands-on-letting-ai-coding-agents-control-an-android-emulator-over-mcp-45399a2b4d77) — third-party analysis of planner/operator/safety/checker separation.
29. [Medium: Gotcha on-device agent](https://medium.com/data-science-in-your-pocket/i-gave-an-llm-full-control-of-my-android-phone-heres-what-happened-9eac31a3cb84) — practitioner report on local agent execution and its limitations.

## Benchmarks and research analysis

30. [AI Multiple: mobile agents tested across 65 tasks](https://aimultiple.com/mobile-ai-agent) — third-party benchmark comparison; use its task mix and reported results as context, not as a substitute for SAHAB device tests.
31. [SOTA2: GUI-agent task execution leaderboard](https://www.sota2.com/research/sota/gui-agent-task-execution-on-androidworld-mobileminiwob-plus-plus-and-droidtask) — compare latency and task success across benchmark settings.
32. [V-Droid project page](https://v-droid-agent.github.io/) — verifier-driven action selection and postcondition checking.
33. [V-Droid paper (Microsoft Research listing)](https://www.microsoft.com/en-us/research/publication/advancing-mobile-gui-agents-a-verifier-driven-approach-to-practical-deployment/) — verifier-driven mobile-agent architecture and evaluation.
34. [Mobile-Agent-v3.5 paper](https://arxiv.org/abs/2602.16855) — grounding, planning, action semantics, trajectory generation and long-horizon memory.
35. [AndroidWorld paper](https://arxiv.org/abs/2405.14573) — reproducible Android task setup, success checks and robustness evaluation.
36. [MobileAgentBench paper](https://arxiv.org/abs/2406.08184) — mobile-agent task benchmark design.
37. [DroidTask / GUI-agent evaluation tables](https://aclanthology.org/2025.emnlp-main.1346.pdf) — comparative task/action metrics.
38. [Phone GUI-agent benchmark review](https://openreview.net/pdf/f6d3034cfa1948967181ce02e0c2c787face7f0d.pdf) — dimensions such as completion awareness, action quality and efficiency.

39. [AgenticMart mobile-agent catalog](https://agenticmart.org/mobile-agents) — third-party directory comparing community phone agents and MCP servers; use it to discover candidates, then verify every claim against the actual repository.
40. [Repoworthy: Mika project profile](https://repoworthy.com/mika) — independent project-health and activity snapshot; treat popularity/activity metrics as time-sensitive metadata.
41. [Olud: Mika project profile](https://olud.ai/project/wangzan101-mika.html) — independent project summary and language/license metadata; verify current details at the upstream repository.

## Additional independent projects and fresh research — 2026-11-27

These are additional candidates beyond the first survey. They are community projects or independent research artifacts; they are not SAHAB dependencies and their README claims are not device qualification.

42. [Coati Agent](https://github.com/coati-os/coati-agent) — on-device Android agent reporting cross-app task execution, per-app manuals, and result-screen verification; compare how it distinguishes per-step completion from overall task completion.
43. [GAgent](https://github.com/shenhao-stu/GAgent) — self-evolving Android/iOS agent with local vision, reusable procedures and verified experience; inspect its memory promotion boundary and local execution model.
44. [Juyu Phone Agent](https://github.com/goehou/Juyu-phone-agent) — AccessibilityService plus screenshot/gesture loop with visible action overlay; compare transparency and pause/stop affordances.
45. [Android Global Agent](https://github.com/TQYM/android-global-agent) — Android 11+ semantic/visual agent with sensitive-operation handoff; compare its permission and privilege boundaries.
46. [jev-mobile](https://github.com/lanbaoshen/jev-mobile) — typed bounded action loop for Android/HarmonyOS with revisioned snapshots and stale-reference rejection; compare this to SAHAB's action identity and evidence freshness.
47. [AutoLXB](https://github.com/wuwei-crg/AutoLXB) — route-then-act model for repeatable tasks with visual fallback; compare deterministic route reuse and trace recovery.
48. [Omni](https://github.com/stevancarlon/omni) — native Kotlin Android agent with a self-hostable backend; compare service/UI separation and backend trust boundaries.
49. [Android Agent by Fox-Islam](https://github.com/Fox-Islam/android-agent) — on-device Accessibility agent with checklist and user-question handling; compare task pause/resume and known platform limitations.
50. [ClosePaw](https://github.com/imoonkey/closepaw) — Kotlin Android phone-use agent; inspect task orchestration, tool gating and service lifecycle.
51. [OpenPhoneUse](https://github.com/joungminsung/OpenPhoneUse) — Android-native agent with explicit confirmation around sensitive sends, deletion and payments; compare consent gates.
52. [BoxAgent](https://github.com/boxshell-org/BoxAgent) — Kotlin/Rust on-device agent with atomic tools and risk-based confirmation; compare tool granularity and action batching.
53. [Midscene Android](https://github.com/lhuanyu/midscene-android) — community Android/HarmonyOS head-unit agent; compare local runtime packaging and real-device workflow traces.
54. [MobiAgent](https://github.com/badhope/MobiAgent) — Android/HarmonyOS mobile agent with planner/decider separation and record/replay acceleration; compare reusable route evidence.
55. [OMG-Agent](https://github.com/Safphere/OMG-Agent) — open mobile GUI agent client; compare model adapters and the distinction between desktop controller and device executor.
56. [AutoGLM community framework site](https://www.autoglmai.net/) — independent explanatory site for observable Android/HarmonyOS action loops and human approval; verify implementation details against the linked upstream code.
57. [AndroidDaily benchmark analysis](https://rainpot.github.io/blog/2026-06-18-androiddaily-verifiable-mobile-gui-benchmark/) — independent technical analysis of process-verifiable evaluation on closed-source Android apps; useful for designing intermediate-step evidence.
58. [Awesome Agent Benchmarks](https://github.com/dataanswer/awesome-agent-benchmarks) — cross-project benchmark index including Mobile-Env, B-MOCA, AndroidWorld, AndroidArena, ANDROIDLAB and AITW.
59. [Awesome CUA Accessibility frameworks](https://github.com/AwesomeCUA/Awesome-CUA-Accessibility/blob/main/docs/frameworks.md) — community index of Android agent implementations, GUI-CIDER, GUIPivot, MobileRL and memory-routing work.
60. [MobileWorldSafety paper](https://arxiv.org/abs/2608.17659) — evaluates environmental-injection risks in real Android GUI tasks; use it to create hostile-screen and untrusted-text test cases.
61. [MobiInfer paper](https://arxiv.org/abs/2611.08496) — studies workload-aware inference and structured action generation for on-device mobile agents; useful for later latency optimization, not a reason to weaken verification.
62. [Android Harness](https://github.com/yang1ming/android-harness) — host-side ADB primitives for screenshots, UI inspection, diagnostics and extensible skills; compare its deterministic harness/testing boundaries.
63. [Android automation topic index](https://github.com/topics/android-automation) — discovery feed for new projects such as PokeClaw and droid-mcp; treat topic listings as leads, not verified evidence.

### Engineering conclusions from this round

- **Memory must be scoped by the whole observed journey.** Matching only the first and last package is insufficient: a task can leave an app and return. A single-app recipe must be suppressed if any observed step boundary belongs to another package.
- **Step success and task success are different.** A cross-app workflow needs evidence for each app transition and its postcondition; a final success flag alone cannot safely create reusable per-app procedures.
- **Use a bounded action vocabulary.** Typed actions, snapshot revisions, stale-reference rejection, and human handoff reduce the risk of acting on an obsolete screen.
- **Treat visible third-party content as untrusted.** Environmental instructions inside messages, pages, notifications or OCR must never authorize sending, deleting, purchasing, permission changes or credential entry.
- **Do not copy a project wholesale.** Check its license, data flows, external services, threat model, platform/API levels and device assumptions before borrowing a design.

## Fresh source review — 2026-11-27 (recovery, stale targets, and decision integrity)

The following sources add implementation details and evaluation cases. These are independent repositories, community reports, or research papers; reported metrics are not SAHAB results.

64. [TouchPilot documentation](https://touchpilot.github.io/touchpilot-docs/) — typed permissioned tools, risk levels, explicit approvals, local audit logs, and editable skills. Compare the enforceable tool boundary, not the marketing claims.
65. [TouchPilot feature architecture](https://touchpilot.github.io/features/) — redacted audit arguments, approval tiers, local-first routing and success criteria.
66. [agent-android](https://github.com/squaduplabs/agent-android) — snapshot-scoped element references, generation counters, stale-reference rejection, and explicit error codes. Its host-side ADB design is a test-harness reference, not a SAHAB runtime dependency.
67. [Android Use](https://github.com/j0taaa/android-use) — sequential foreground task owner, durable action journal, unique snapshot references, target revalidation, pause/question/stop states, and atomic journal writes.
68. [mobile-agent](https://github.com/gesposito/mobile-agent) — explicit degraded/warning outcomes when the UI did not settle, an action landed elsewhere, or typed text could not be read back.
69. [OpenPhoneUse](https://github.com/joungminsung/OpenPhoneUse) — user-confirmation gates for irreversible operations and an explicit account of what data leaves the device.
70. [Coati Agent](https://github.com/coati-os/coati-agent) — host-grounded per-action verification, per-app memory, and explicit unverified completion reporting.
71. [Coati paper](https://arxiv.org/abs/2611.02644) — independent evaluation of host evidence, action verification and per-app procedural memory; its reported benchmark numbers must not be transferred to SAHAB.
72. [DIBench](https://arxiv.org/abs/2610.06898) — decision-integrity probes showing why a task can appear completed while a deceptive UI steers selection away from the user's constraints.
73. [MIRAGE](https://arxiv.org/abs/2605.28116) — context-aware prompt injection through ordinary user-generated mobile content; useful for hostile-message and OCR-content tests.
74. [MobileWorldSafety](https://arxiv.org/abs/2608.17659) — Android app safety tasks with observable risk indicators and separate safety/capability outcomes.
75. [AndroidDaily](https://arxiv.org/abs/2605.27761) — process-aware, step-level evaluation on closed-source apps when internal app state is unavailable.
76. [AppSim-Bench](https://arxiv.org/abs/2609.07712) — reproducible simulated apps and cross-app task evaluation to reduce uncontrolled live-app variation.
77. [MobilePA-Bench](https://arxiv.org/abs/2608.23035) — stateful tool ordering, memory use, skill reuse and long-horizon mobile planning tests.
78. [OpenMobile-2](https://arxiv.org/abs/2610.14157) — scalable mobile interaction trajectories and hybrid GUI/app-native tool workflows.
79. [OS-Omni](https://arxiv.org/abs/2611.34232) — persistent state, trajectory logging and executable final-state evaluation across long workflows.
80. [Stack Overflow: refreshing AccessibilityNodeInfo](https://stackoverflow.com/questions/44921893/android-accessibilitynodeinfo-refresh-and-recycle) — a previously acquired node can become stale after UI actions; refresh or reacquire from the live root.
81. [Stack Overflow: popup windows and AccessibilityService](https://stackoverflow.com/questions/78994459/how-to-access-elements-in-popup-using-accesssibility-service-in-android) — window transitions and event-driven reacquisition rather than assuming the old tree remains valid.
82. [Reddit: real-device AccessibilityService failure](https://www.reddit.com/r/androiddev/comments/1msraxp) — community report of service instability on physical devices despite emulator success; use as a test prompt, not proof of a universal platform defect.
83. [Reddit: re-reading screen before every tap](https://www.reddit.com/r/AgentsOfAI/comments/1y5g91n/i_built_an_android_agent_that_rereads_the_screen/) — practitioner discussion of stale targets, screen diffs, bounded replanning and interruption checkpoints.
84. [Reddit: service watchdog and recovery](https://www.reddit.com/r/aiagents/comments/1y22r0m/my_android_agents_accessibility_service_kept/) — practitioner account of AccessibilityService termination and watchdog recovery; SAHAB should not copy automatic replay of uncertain in-flight actions.
85. [Medium: on-device Android agent lessons](https://medium.com/data-science-in-your-pocket/i-gave-an-llm-full-control-of-my-android-phone-heres-what-happened-9eac31a3cb84) — hands-on discussion of on-device execution, screen observation and operational limitations.
86. [GitHub mobile-agent topic](https://github.com/topics/mobile-agent) — discovery feed for recently updated agent projects; candidate listings require source, license and implementation review.

### What changed in SAHAB after this review

- A step-boundary package observation that cannot be read is now retained as an empty sentinel. It is not silently discarded; the app-scoped recipe policy rejects the trace.
- SAHAB's interruption marker remains informational after process death. It does not replay a possibly completed send, delete, submit, or other in-flight action.
- The next design step is a durable action journal with explicit states such as PREPARED, DISPATCHED, VERIFIED, FAILED and UNKNOWN. UNKNOWN must require fresh observation or user confirmation, never automatic replay.
- Target references should be scoped to a fresh screen snapshot/generation. A changed window or structural screen invalidates old references before another action.
- Completion evaluation should separate: (a) action dispatch accepted, (b) target postcondition verified, (c) task-level goal verified, and (d) decision integrity preserved against deceptive screen content.

## How SAHAB should use these sources

- Treat external code as untrusted input. Read the license, inspect dependencies, and review the exact implementation before adapting anything.
- Prefer transferable design patterns over wholesale code copying: observe-plan-act-verify, typed actions, fresh target identity, per-step postconditions, bounded retries, explicit approval, and traceable evidence.
- Keep Android Accessibility as the primary semantic source. Use screenshots/OCR as complementary evidence; visual coordinates alone must never authorize an action.
- Do not persist message bodies, transcripts, screenshots, contact details, OTPs, passwords, or raw screen text as learning data.
- Evaluate agent quality with repeatable task fixtures, explicit success predicates, negative/ambiguous cases, cancellation, app switches, and real-device runs.
- A benchmark result or a project's README is not proof that the same behavior works on SAHAB, OnePlus 13, Android 16, or any particular third-party app.
- Do not add a dependency or enable external services merely because a project demonstrates a capability. SAHAB's existing platform and privacy constraints remain authoritative.

## Current SAHAB application priorities

1. Keep task-graph validation aligned with the executor's actual terminal behavior.
2. Extend verified learning to cross-app steps only when each step has its own app/screen context and a confirmed outcome.
3. Preserve action identity and evidence freshness through app/window transitions.
4. Build a repeatable task-evaluation set inspired by AndroidWorld, MobileAgentBench and DroidTask, adapted to installed apps and explicit user consent.
5. Keep builds, tests, lint, CI and device qualification manual unless the user explicitly requests them.


## Independent local-model and scalable-asset survey — 2026-11-27

The following community projects and practitioner resources were reviewed as implementation leads for optional Android inference, model lifecycle, local RAG and resource management. They are not SAHAB dependencies; README claims are not SAHAB device measurements.

87. [Open Horizon](https://github.com/XYETHER/Open-Horizon) — Android local agent using a compact GGUF model; compare resumable model downloads and app-owned workspaces.
88. [Cairn](https://github.com/Giedel/Cairn) — native llama.cpp Android assistant; compare JNI/runtime separation, KV-cache reuse and ARM optimization.
89. [Vesta](https://github.com/RisorseArtificiali/vesta) — local Android assistant with model manager, document RAG and action confirmation; inspect tool authorization and device evidence.
90. [PocketOrca-LLM](https://github.com/PocketOrca/PocketOrca-LLM) — Qualcomm-oriented inference, multi-engine routing and local retrieval; compare hardware detection and thermal constraints.
91. [Llamatik](https://github.com/llamatik/Llamatik) — Kotlin SDK spanning inference, agent workflows, memory and RAG; compare provider-neutral contracts and approval pipeline.
92. [llama.kt](https://github.com/tensai-app/llama.kt) — Kotlin/Android JNI binding for GGUF inference; inspect native lifecycle and ABI support.
93. [PrismLocal](https://github.com/gthgomez/PrismLocal) — Android inference with resumable checksum-verified downloads and SQLite vector retrieval.
94. [ToolNeuron](https://github.com/vapordude/ToolNeuron-cai) — Android local AI with encrypted storage, model selection and knowledge packs.
95. [OUCAI](https://github.com/ZalanLykos/OUCAI) — local LLM/VLM app; compare model/runtime selection and modality separation.
96. [Pocket-AI](https://github.com/Airuxn/Pocket-AI) — Android model catalog and per-model memory estimates; compare device-fit disclosure.
97. [OpenWeights](https://github.com/ExperimentalMachines/openweights) — Android app supporting multiple local model runtimes; compare format-based runtime dispatch.
98. [llmedge](https://github.com/Aatricks/llmedge) — Android inference library covering GGUF, speech, OCR and RAG; compare modality maturity boundaries.
99. [Vireo Android](https://github.com/kareem1207/vireo-android) — local model manager, thermal governor and PDF RAG; compare model catalog/runtime separation.
100. [AiPaca](https://github.com/dojekon/AIPaca) — Android GGUF server wrapper with resumable downloads and health checks.
101. [Android AI Kit](https://github.com/its-hazratbilal/android-ai-kit) — modular Kotlin/JNI inference API; compare minimal adapter surface.
102. [Offline AI Assistant](https://github.com/its-hazratbilal/offline-ai-assistant) — local GGUF Android assistant; compare model switching and private persistence.
103. [ProjectCharlie](https://github.com/vinaytz/ProjectCharlie) — constrained-budget offline voice assistant; compare explicit RAM budgeting.
104. [Hugging Face edge inference guide](https://huggingface.co/blog/llm-inference-on-edge) — community tutorial on quantization and mobile inference tradeoffs.
105. [SQLite vec1 extension](https://www.sqlite.org/vec1.html) — vector search extension design; evaluate Android portability and index-size tradeoffs.
106. [SQLite WAL overview](https://sqlite.org/wal.html) — transaction durability and concurrency behavior relevant to local stores.
107. [Android SQLite performance notes](https://developer.android.com/topic/performance/sqlite-performance-best-practices) — storage and WAL tuning context; device-specific durability still needs deliberate selection.

### Findings for SAHAB

- Keep model bytes outside the base APK and ordinary Git history; store versioned manifests and checksums in the repository.
- Resumable download, SHA-256 verification and atomic promotion form one safety contract. Partial or mismatched assets must never become loadable.
- Quantization reduces weight storage and often runtime memory, but does not remove KV-cache, compute-buffer, context-length, thermal or battery costs.
- Prefer one inference backend initially. Multiple runtimes increase APK size, native ABI complexity, test surface and failure modes.
- Use SQLite FTS and deterministic package/action lookup first. Vector retrieval is optional and must be justified by benchmark data.
- Model output remains an untrusted proposal. The typed task planner, action verifier and safety gate retain execution authority.
- Separate reusable public knowledge from private notebooks and task experiences. Never train or index personal messages, transcripts, contacts or raw screen content.


## Independent Android local-model and download implementation references — 2026-11-27

Additional community and practitioner references reviewed for SAHAB's asset-manager design. These are comparison inputs, not dependencies; inspect current source, exact license and device evidence before reuse.

108. [OpenWeights Android](https://github.com/ExperimentalMachines/openweights) — runtime routing, device-fit estimates, resumable downloads and GGUF/ExecuTorch model support.
109. [AiPaca](https://github.com/dojekon/AIPaca) — foreground inference service, resumable multi-connection downloads, SHA-256 verification and runtime profiles.
110. [PrismLocal](https://github.com/gthgomez/PrismLocal) — WorkManager-based model retrieval, SHA-256 validation and private local RAG.
111. [MobileCore](https://github.com/Harzva/mobilecore) — model import, preflight, exact byte/hash verification, atomic app-private placement and benchmark telemetry.
112. [llama.kt](https://github.com/tensai-app/llama.kt) — Kotlin JNI integration surface for llama.cpp.
113. [OUCAI](https://github.com/ZalanLykos/OUCAI) — Android GGUF and vision-language inference project.
114. [LocalSLM](https://github.com/rushi-gulum/LocalSLM) — model manager and WorkManager download implementation to inspect.
115. [OnDeviceLLM-Android](https://github.com/krtarunsingh/OnDeviceLLM-Android) — multi-runtime Android starter and model-pack organization.
116. [Android local LLM guide](https://github.com/renyouwumingda/Android-Local-LLM) — Chinese-language implementation notes for import/download and model sizing.
117. [llmobi](https://github.com/12ziyad/llmobi) — GGUF magic, catalog hash, private partial files and atomic installation patterns.
118. [Ollama Mobile](https://github.com/jaypetez/ollama-mobile) — quantization-aware size arithmetic, private storage and hybrid retrieval design.
119. [XDM Android downloader](https://github.com/itsolaph/xdm) — HTTP Range segmentation, ETag/Last-Modified validation and persisted resume state.
120. [Android long-running WorkManager guidance](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running) — foreground worker behavior and Android 16 job-quota caveat.
121. [Android SQLite performance guidance](https://developer.android.com/topic/performance/sqlite-performance-best-practices) — practical database access and transaction considerations.
122. [SQLite RAG](https://github.com/sqliteai/sqlite-rag) — FTS5/vector hybrid search and reciprocal-rank fusion.
123. [VectorLite](https://github.com/kkokotero/VectorLite) — Android-first SQLite/vector platform; assess stability and native extension support.
124. [SQLite extension Android guide](https://github.com/sqliteai/sqlite-extensions-guide/blob/main/platforms/android.md) — Android extension loading and alternative SQLite distributions.
125. [DEV SQLite hybrid-search comparison](https://dev.to/ashish_mishra_26/whats-the-sqlite-equivalent-for-full-text-and-vector-search-38i8) — community comparison of FTS and vector options.
126. [Redplug Tellama guide](https://redpluglab.github.io/tellama/guide/) — community walkthrough for local Android model setup and API use.
127. [Reddit local Android LLM discussion](https://www.reddit.com/r/LLMStudio/comments/1v0f79j/tellama_run_local_llms_ondevice_on_android_with/) — practitioner discussion; claims require independent verification.
128. [OfflineLLM Android](https://github.com/jegly/OfflineLLM) — private local inference and minimal data-retention design.
129. [Talaria Android agent](https://github.com/h3x-levi/talaria) — local agent orchestration, context compression and app-private persistence.

### New design consequences

- The strongest independent implementations converge on private partial files, range-resume validation, exact length/hash checks, and atomic promotion; SAHAB should treat these as one inseparable acceptance gate.
- WorkManager is not automatically the right answer for every long transfer on Android 16; the user-visible transfer mechanism and platform quota behavior must be evaluated before implementation.
- Model-fit estimates must include runtime overhead and context/KV cache; file-size-only selection is unsafe.
- Keep the first backend narrow and benchmarked. A multi-runtime catalog can be a later extension, not a first integration.
- Hybrid search is not a mandate to bundle a native vector extension. FTS5 remains the portable baseline until Android ABI, licensing and maintenance costs are measured.


## Independent Android agent, inference and transfer references — 2026-11-27 (continued)

The following non-official projects and practitioner resources were reviewed as additional design comparisons. They are research inputs only; no dependency or code was copied into SAHAB. Check the current source, license, maintenance and device evidence before reuse.

130. [TurboDownloader](https://github.com/Rarestardev/TurboDownloader) — Kotlin download manager with persisted progress, pause/resume and foreground notifications; compare its state ownership and merge safety.
131. [Downpour](https://github.com/AlirezaJavan/Downpour) — coroutine-first Android downloader with process-death and network-change recovery; compare its persistent queue and cancellation rules.
132. [SQLite RAG](https://github.com/sqliteai/sqlite-rag) — FTS5/vector hybrid retrieval and reciprocal-rank fusion; use as a comparison, not a reason to add vector extensions prematurely.
133. [OUCAI](https://github.com/ZalanLykos/OUCAI) — Android local LLM and vision-model inference; compare model/runtime separation.
134. [XDM](https://github.com/itsolaph/xdm) — HTTP Range segmentation, persisted resume progress, and ETag/Last-Modified consistency checks.
135. [forge-rag](https://github.com/blittlemore/forge-rag) — local hybrid retrieval with content-hash incremental indexing and SQLite FTS/vector stores.
136. [OpenWeights](https://github.com/ExperimentalMachines/openweights) — device-fit model discovery and multi-runtime dispatch; compare fit disclosure and format boundaries.
137. [Vireo Android](https://github.com/kareem1207/vireo-android) — model downloads with SHA-256, local RAG, thermal governor and benchmark evidence; compare resource gating.
138. [OnDeviceAi](https://github.com/GeoSId/OnDeviceAi) — Android comparison harness for LiteRT and llama.cpp inference; compare controlled benchmark methodology.
139. [SteadyFetch](https://github.com/void-memories/SteadyFetch) — Kotlin resumable transfer SDK with storage preflight and checksum validation; compare cancellation and error propagation.
140. [LocalSLM](https://github.com/rushi-gulum/LocalSLM) — Android model manager, GGUF storage validation and background download architecture.
141. [TinyAI](https://github.com/YashBhadange2006/TinyAI) — Android on-device inference using multiple local runtimes and model formats; compare capability routing.
142. [MobileCore](https://github.com/Harzva/mobilecore) — app-private model placement, byte/hash verification, atomic promotion and runtime benchmark telemetry.
143. [PrismLocal](https://github.com/gthgomez/PrismLocal) — JNI runtime, model lifecycle and memory/thermal governor boundaries.
144. [Omni Android agent](https://github.com/stevancarlon/omni) — experimental Android computer-use agent built around Accessibility interaction; compare perception/action boundaries.
145. [OfflineLLM](https://github.com/jegly/OfflineLLM) — local inference, model import and privacy-minimized diagnostics; compare explicit local-data handling.
146. [VectorLite](https://github.com/kkokotero/VectorLite) — Android-first SQLite/vector platform; assess extension portability and maturity before adoption.
147. [OpenPhoneUse](https://github.com/joungminsung/OpenPhoneUse) — Android Accessibility plus screenshot-driven computer-use workflow; compare explicit confirmation gates.
148. [PocketLlama](https://github.com/technobird22/llama-Android-example) — Kotlin/JNI llama.cpp example with backend and quantization benchmarking; treat as a proof of concept.
149. [DownloadLib](https://github.com/jlcvp/DownloadLib) — Android download pause/resume and integrity verification for intermittent networks.
150. [llama.kt](https://github.com/tensai-app/llama.kt) — Kotlin JNI binding for GGUF inference; compare the minimal native-runtime adapter surface.
151. [Android local inference field notes](https://satz1483.github.io/posts/on-device-ai-android.html) — practitioner report on GGUF import, app-private storage and native integration pitfalls.

### Implementation impact for the new preflight policy

- Model download bytes are not a safe proxy for peak inference RAM. The caller must separately budget model weights, runtime allocations, context/KV cache and a safety reserve.
- A resumed transfer should budget only remaining bytes, but a copy-based promotion must budget its extra duplicate space. A same-filesystem atomic rename can pass zero additional promotion-copy bytes.
- Unknown storage or memory capacity must block automatic installation rather than silently treating unknown as sufficient.
- Benchmark reports from emulators and other phones are not transferable as OnePlus 13 measurements; SAHAB must collect its own peak-memory and thermal evidence.


## Independent download-engine and model-fetch references — 2026-11-27 (continued)

Additional non-official implementation leads reviewed for transfer semantics, persistence, scoped storage, model retrieval and Android background execution. These are comparison references, not adopted dependencies; inspect current source, maintenance, license and failure behavior before reuse.

152. [Sibi Download Manager](https://github.com/espitman/sibi-download-manager) — Kotlin/Compose, OkHttp, SQLite-backed task history, temporary-file publication and retry state.
153. [Mobile Download Manager](https://github.com/mirajabi/MobileDownloadManeger) — Android library with parallel ranges, pause/resume, process-death scheduling and foreground notification handling.
154. [Ferry](https://github.com/nthuat/ferry) — Kotlin Multiplatform model-repository fetcher for Hugging Face, ModelScope and Ollama; checks disk capacity and per-file SHA-256 before publication.
155. [Houny Downloader](https://github.com/Houny/Downloader) — legacy Android HTTP(S) downloader; useful as a simple pause/resume baseline, not a production recommendation.
156. [SimpleDownloader](https://github.com/jeetarc/SimpleDownloader) — Android download task persistence, HTTP Range resume, scoped storage, retries and foreground controls.
157. [Hydra Downloader](https://github.com/khsuzan/hydra-downloader) — pluggable Android/KMP download engine with SQLite byte checkpoints, range partitioning and scoped-storage sinks.
158. [Fetch2 Android](https://github.com/Kutikov/fetch2-android) — mature Android download API with persistence, retry, network constraints and SAF/content-provider support.
159. [Kdownloader](https://github.com/varungulatii/Kdownloader) — Kotlin-first Android download library; compare API and lifecycle design against newer alternatives.
160. [Nimbus](https://github.com/giovanniandreuzza/Nimbus) — transport-independent Kotlin Multiplatform download state machine with typed errors and pluggable HTTP transport.
161. [Downstorm](https://github.com/enaium/downstorm) — KMP segmented downloader with persisted parts, resume and local end-to-end HTTP test server.
162. [Suman File Downloader](https://github.com/Suman942/file-downloader) — coroutine/HttpURLConnection implementation with Range resume and persisted progress.
163. [Tug Android](https://github.com/nanio-dev/Tug-Android) — modular HTTP download engine, SQLite persistence, per-piece resume, checksum support and storage publication.
164. [SimpleDownloader on SourceForge](https://sourceforge.net/projects/simpledownloader-jeearc/) — project release/distribution record and feature summary; verify against upstream source before adoption.
165. [Tauri Download Plugin](https://github.com/silvermine/tauri-plugin-download) — Kotlin Android download module using WorkManager, foreground notifications and HTTP Range resume.
166. [Local Android AI](https://github.com/renardoberou/Local-android-AI) — sample Android GGUF model downloader and llama.cpp integration; treat README performance claims as device-specific hypotheses.

### Transfer-policy consequences

- Persisted progress alone is insufficient: resume must bind the partial file to the exact remote object using a strong ETag or Last-Modified validator and the expected total length.
- A server returning HTTP 200 to a resumed request must never be appended at a nonzero offset; restart into a clean partial file instead.
- Content-Encoding must remain identity for byte-offset resume unless the transport explicitly defines and validates encoded-byte offsets.
- Publication to shared storage is a separate concern from model installation. SAHAB should keep model bytes app-private and only promote a fully length- and SHA-256-verified file.
- A reusable downloader is not automatically suitable: compare minSdk, foreground-service type, persistence backend, license, dependency tree, cancellation semantics and process-death behavior before integration.

## Independent Android transfer, integrity and local-model references — 2026-11-27 (continued)

The following 19 community projects were reviewed as additional non-official implementation leads. They are not SAHAB dependencies, and their README descriptions are not proof of correctness or compatibility. Source, license, dependency graph, maintenance and device behavior must be checked before adoption.

167. [Downpour](https://github.com/AlirezaJavan/Downpour) — coroutine-first Android transfer queue with Room state, cancellation semantics and process-death recovery.
168. [TurboDownloader](https://github.com/Rarestardev/TurboDownloader) — Kotlin/Coroutines/Room/OkHttp downloader; compare pause/resume state ownership and foreground notification handling.
169. [FileDownloader](https://github.com/wlfcolin/file-downloader) — established Android HTTP(S) downloader with breakpoint resume, retry and large-file handling; inspect legacy API and storage assumptions.
170. [Sieve Android](https://github.com/Massivemiike/sieve-android) — Android media downloader with persistent background queue and restart continuation; inspect licensing and avoid importing unrelated media extraction features.
171. [Media Downloader](https://github.com/mohamedahmed10032/media-downloader) — Kotlin/Compose segmented HTTP downloads, sidecar progress, queue and bounded retry; compare its transfer metadata boundary.
172. [HashPony Android](https://github.com/norsehorse-dev/HashPonyAndroid) — local streamed digest calculation and checksum-file verification; useful for integrity UX and large-file hashing.
173. [OfflineSampleApp](https://github.com/jshvarts/OfflineSampleApp) — offline-first Android sample with persistent queue and Room-backed synchronization; compare separation of durable state from execution.
174. [ReteGet](https://f-droid.org/en/packages/com.reteget/) — small Android downloader with Range/If-Range resume, bounded retries and credential masking; inspect its redirect and authentication policy.
175. [dlm-Android](https://github.com/frebergguru/dlm-Android) — Android port of a segmented C download engine with SQLite queue, foreground service and Kotlin scheduler.
176. [Trunk Android](https://github.com/nawin-viswajith/trunk-android) — local GGUF model discovery/download app; compare separation of catalog browsing from on-device inference.
177. [llmobi](https://github.com/12ziyad/llmobi) — Android local-model manager with private partial files, size/magic/hash checks and atomic installation.
178. [Android-Local-LLM](https://github.com/renyouwumingda/Android-Local-LLM) — Android GGUF download/import and llama.cpp integration; compare model onboarding and storage recovery.
179. [LM Playground](https://github.com/andriydruk/LMPlayground) — Android local LLM application with model downloads, on-device retrieval and multimodal input; compare runtime/model lifecycle boundaries.
180. [FileSigner Android](https://github.com/pzverkov/FileSigner-Android) — streaming SHA-256/ECDSA file operations and Android Keystore boundaries; useful security comparison, not a downloader.
181. [0x56erify](https://github.com/0x56dev/0x56erify) — Android streamed SHA-256/SHA-512 verification through SAF with no broad storage access.
182. [Qwen3 Android App](https://github.com/dankphael/qwen3-android-app) — first-run large GGUF retrieval and local inference; inspect retry/recovery and model/device assumptions.
183. [HushAI Android](https://github.com/hushai-app/hushai-android) — local Qwen inference and first-run model download; compare app-private model lifecycle and RAM disclosure.
184. [Velocity Download Manager](https://github.com/izzyjere/velocity) — Java Android downloader with Room recovery, multipart transfer and digest-checked updater; compare update integrity and queue recovery.
185. [Aurora Downloader](https://github.com/abapqlcm/Aurora-Downloader) — early Android segmented downloader using resource probing, Range/ETag detection and size verification; treat maturity claims cautiously.

### State-machine design consequences

- Durable transfer metadata must be independent from the worker or foreground service that moves bytes. A process restart restores a record, not permission to blindly replay an in-flight write.
- On process death, active records return to a paused/recovery state. The downloader must inspect the partial file, re-probe the remote object and validate the validator and byte count before resuming.
- A remote-object change clears the old offset and validator. The next request begins at byte zero in a fresh partial file.
- A terminal installation state is reachable only after the exact manifest byte count and SHA-256 have been verified; state transitions alone never prove the file contents.
- Android 16 execution strategy remains a separate integration decision. Compare user-initiated data transfer jobs, foreground services and WorkManager against the exact task, notification and quota constraints before wiring a scheduler.

## Independent Android persistence, encryption and transfer references — 2026-11-27 (continued)

These additional community projects and practitioner repositories were reviewed for durable SQLite state, encrypted local storage, offline-first transactions, atomic backup/restore and crash-resilient transfer. They are research inputs only; none is adopted as a SAHAB dependency. Verify current source, license, maintenance, Android compatibility and failure behavior before reuse.

186. [Android Encrypted Room Database Example](https://github.com/Lenz-K/android-encrypted-room-database-example) — Kotlin Room + SQLCipher setup and Keystore-backed passphrase storage; compare key lifecycle and migration caveats.
187. [KMP Encrypted Room Database](https://github.com/Desquared/kmp-encrypted-room-database) — encrypted Room/SQLCipher across Android and iOS, including migration examples; compare platform boundaries.
188. [EncryptedRoomDB](https://github.com/munbonecci/EncryptedRoomDB) — Room + SQLCipher learning project with clean-architecture separation; inspect dependency and key-handling details.
189. [Room SQLCipher sample](https://github.com/raheemadamboev/room-sqlcipher) — Android Room encryption sample with Jetpack security; compare encrypted database initialization.
190. [Sealite](https://github.com/pasichDev/sealite) — SQLCipher-backed androidx.sqlite driver with explicit wrong-key/corruption handling and key-wiping guidance.
191. [Door](https://github.com/UstadMobile/door) — offline-first Room/SQLite data layer and generated repositories; compare source-of-truth and sync separation.
192. [Kryptos Android](https://github.com/mfaizalzain/KryptosAndroid) — encrypted Room vault, Keystore key wrapping and encrypted backup design; inspect threat model and licensing.
193. [E-Rezept App Android](https://github.com/gematik/E-Rezept-App-Android) — production-oriented encrypted Room/SQLCipher configuration with distinct debug/release behavior; compare key provisioning and migration policy.
194. [Offline First Kotlin Demo](https://github.com/rvirayii-est/offline-first-kotlin-demo) — transactional outbox and idempotent operation IDs; useful for stale-worker and exactly-once-effect reasoning.
195. [FileTransfer Android](https://github.com/Ankan947/FileTransfer) — Room-backed chunk transfer, foreground execution and crash recovery; compare progress checkpoint ordering.
196. [NULVEX](https://github.com/AndroidIRCx/NULVEX) — encrypted offline-first notes, vault key management and lifecycle separation; compare encrypted local metadata boundaries.
197. [Kotlin FHIR Engine](https://github.com/ohs-foundation/kotlin-fhir-engine) — platform-aware encrypted SQLite/SQLCipher storage and explicit refusal behavior when encryption is unavailable.
198. [Android Room CRUD](https://github.com/salvoventura/android-room-crud) — small Kotlin Room CRUD baseline; useful for DAO/repository ownership and schema readability.
199. [SQLCipher for Android](https://github.com/sqlcipher/android-database-sqlcipher) — upstream Android SQLCipher implementation and encryption format reference; not assumed compatible without dependency review.
200. [Android Room Example](https://github.com/irontec/android-room-example) — compact Kotlin Room persistence example; compare entity/DAO lifecycle without adopting its legacy dependencies.
201. [Room Safe Archive](https://github.com/buxerr/room-safe-archive) — versioned encrypted SQLite snapshot archive with AES-GCM authentication and SHA-256 integrity checks; compare backup/restore boundaries.
202. [Encly](https://github.com/pasichDev/Encly) — offline encrypted Android notes/tasks with Room and SQLCipher; compare local-only data architecture.
203. [Android RoomDB Usage Demo](https://github.com/AOShei-Teaching/ANDROID-RoomDB_Usage_Demo) — Room/SQLite CRUD and Flow sample; compare database singleton and observable data patterns.

### Implementation impact for SAHAB

- Keep transfer records in a dedicated app-private SQLite database, separate from notebook content and model byte files; this avoids coupling unrelated data lifecycles.
- Use one atomic SQL update with an expected revision to prevent a stale worker from overwriting a newer pause/cancel/recovery decision.
- Persist only non-secret transfer metadata. Never store source URLs, credentials, cookies, authorization headers, or response bodies in transfer rows or diagnostics.
- Database transaction durability does not prove that the matching partial file bytes reached stable storage. The future writer must order file flush, byte-count checkpoint and metadata commit, then reconcile both after process death.
- Encryption is not automatically required for every metadata table; if future records contain user-specific or secret material, reassess the threat model and key lifecycle rather than silently reusing the notebook encryption key.
- Room/SQLCipher samples are not a reason to add new dependencies now. SAHAB already uses platform SQLiteOpenHelper and has no Room dependency in its app module; the first transfer store therefore follows the existing dependency footprint.

## Independent download-engine and crash-consistency references — 2026-11-27 (file-store implementation)

The following 15 third-party projects/articles were compared for the file/metadata boundary, durable progress checkpoints, resume validation, bounded streaming, atomic publication, retry behavior and Android execution constraints. They are research references only; no downloader dependency was copied or adopted.

204. [XDM Android](https://github.com/itsolaph/xdm) — Room-backed per-segment progress, ETag/Last-Modified/size revalidation, and private storage fallback; compare process-restart recovery and redirect credential stripping.
205. [chunked-downloader](https://github.com/thejesusyung/chunked-downloader) — bounded streaming writes, .part staging, atomic promotion and retry classification; its own README marks resumability as out of scope, so do not treat it as a complete resume reference.
206. [MobileDownloadManeger](https://github.com/mirajabi/MobileDownloadManeger) — flushed checkpoints, pause/reboot behavior and byte-range downloads; inspect its weak/missing ETag behavior carefully.
207. [Suman File Downloader](https://github.com/Suman942/file-downloader) — HttpURLConnection + coroutine queue and persistent progress; compare the no-new-network-dependency approach.
208. [Hydra Downloader](https://github.com/khsuzan/hydra-downloader) — SQLite chunk checkpoints, app-private storage, FileChannel syncing and notification throttling.
209. [FileTransfer Android](https://github.com/Ankan947/FileTransfer) — crash recovery and database-backed transfer state; use as a comparison, not proof of production maturity.
210. [TurboDownloader](https://github.com/Rarestardev/TurboDownloader) — Kotlin multi-thread transfer, persistence and service controls; compare dependency weight and ownership boundaries.
211. [Ketch](https://github.com/khushpanchal/Ketch) — WorkManager-based pause/resume API; compare scheduling trade-offs rather than adopting it blindly on Android 16.
212. [android-file-downloader](https://github.com/PriyadarshiniNB/android-file-downloader) — coroutine/HttpURLConnection progress and pause/resume example; compare simple transport interfaces.
213. [Downpour](https://github.com/AlirezaJavan/Downpour) — serialized transfer state machine, process-death recovery and checksums; compare stale-worker exclusion.
214. [media-downloader](https://github.com/mohamedahmed10032/media-downloader) — segmented Range transfers, sidecar state and bounded retry/backoff; only the transport concepts are relevant to model assets.
215. [Downstorm](https://github.com/enaium/downstorm) — persisted part files, per-piece retry and resume after app restart; compare multipart file layout.
216. [AndroidTransferServer](https://github.com/Code-xed/AndroidTransferServer) — streamed bodies, Range semantics and FileChannel positioning across local/private and SAF storage.
217. [ReliaDL](https://github.com/PxA-Labs/ReliaDL) — per-chunk SHA-256, retry and fault-tolerance concepts; platform is not Android, so use only for protocol reasoning.
218. [Android Notebook — User-Initiated Data Transfer](https://android-notebook.hanmajid.com/docs/downloads/user-initiated-data-transfer-job) — third-party Kotlin JobService walkthrough for Android UIDT scheduling and notification lifecycle.

### File-store decisions adopted in this checkpoint

- Keep a single sequential writer first. Parallel/chunked downloads require a different durable per-range checkpoint schema and must not be layered onto a single byte-offset record.
- Sync partial bytes before returning a new progress offset; only then may the caller commit the new SQLite revision. A crash between those steps leaves an uncommitted tail that can be truncated to the previous DB checkpoint.
- If the physical file is shorter than the DB checkpoint, report a mismatch and restart safely; never manufacture missing bytes or silently lower the checkpoint.
- Stream SHA-256 from the exact-size private partial file and re-check immediately before same-directory atomic promotion. Refuse destination overwrite.
- A file rename and SQLite state transition cannot be one cross-resource transaction. Startup reconciliation must handle the crash window after rename but before the READY/INSTALLED database update.
- Android UIDT is a candidate for user-triggered long transfers on API 34+, while Android 16 long-running WorkManager quota behavior must be evaluated against the actual UX. No scheduler is selected in this file-store-only step.

## Independent Android local-model and agent lifecycle references — 2026-11-27 (continued)

The following 15 non-official projects were reviewed as additional comparison material for model acquisition, model lifecycle, local inference boundaries, agent tool authority, background execution and integrity checks. They are research leads only; none is adopted as a SAHAB dependency. Repository descriptions are not proof of correctness, compatibility or security.

219. [OpenWeights](https://github.com/ExperimentalMachines/openweights) — Kotlin Android app with model discovery, remote GGUF metadata inspection, resumable range downloads and SHA-256 verification; compare pre-download fit checks and verified-ready lifecycle.
220. [Pocket-AI](https://github.com/Airuxn/Pocket-AI) — on-device Android LLM app with explicit private model storage, test strategy and architecture notes; compare separation of model assets and app state.
221. [ollama-mobile](https://github.com/jaypetez/ollama-mobile) — Android model manager with resumable checksum-verified downloads, private storage and backup exclusions; compare shard-aware model lifecycle and storage accounting.
222. [LocalMind](https://github.com/tk85457/LocalMind) — Kotlin/Compose GGUF app with model downloads and native llama.cpp integration; compare model compatibility and device requirement disclosures.
223. [Hermit](https://github.com/sutirtha0505/hermit) — Kotlin Android local-model app with model download, Room persistence and JNI runtime; compare the boundary between UI, model manager and inference.
224. [offline-ai-assistant](https://github.com/its-hazratbilal/offline-ai-assistant) — Kotlin/Compose Android assistant with OkHttp model retrieval and local inference; compare downloader/runtime integration without copying its dependency stack.
225. [Pocket AI](https://github.com/Tah10n/pocket-ai) — offline-first mobile model discovery/download workflow; compare explicit model variant selection and the download-to-load transition.
226. [AiPaca](https://github.com/dojekon/AIPaca) — Android GGUF manager with resumable Hugging Face transfers, foreground service, model profiles and benchmarks; compare service lifecycle and cancellation semantics.
227. [OfflineLLM](https://github.com/jegly/OfflineLLM) — Android local inference app emphasizing release integrity, tamper detection and diagnostics; compare verification UX and actionable failure reporting.
228. [IRIS Android](https://github.com/nerve-sparks/iris_android) — Android llama.cpp app with configurable local model downloads and speech interfaces; compare model settings and runtime integration.
229. [DroidLlama](https://github.com/rdiazjr/droid-llama) — Android GGUF app with model lifecycle, cancellation and document retrieval; compare cancellation boundaries and user-visible model management.
230. [OmniDev Workspace](https://github.com/obieda-hussien/OmniDev-Workspace) — Android agent workspace with voice, tool-using agents, learned tasks and model packs; compare tool execution governance and explicit asset verification.
231. [Foundry Local Android](https://github.com/microsoft/FoundryLocalAndroid) — Android local inference SDK with model download/load/unload and coroutine cancellation; compare runtime lifecycle APIs and download ownership.
232. [Local AI Services](https://github.com/lucf15/local-ai-services) — Android model manager plus bound-service SDK, pinned artifact size and SHA-256, and install-before-activate semantics; compare process boundary and model activation gate.
233. [Pocket Assistant](https://github.com/chartmann1590/Pocket-Assistant) — local-first Android assistant with OCR, on-device LLM, learned tasks and a dedicated model worker; compare assistant feature integration and model worker ownership.

### Additional implementation consequences

- Treat model download, model verification, runtime loading and agent tool authorization as separate transitions. A downloaded file is not an active runtime and a model response is not an authorized Android action.
- Prefer pinned manifest identity (version, exact byte length, digest and provenance) over mutable catalogue labels. Recheck the file immediately before promotion or activation.
- Foreground execution and WorkManager are scheduling choices, not durability guarantees; persisted state and file reconciliation remain necessary after process death.
- Keep the first implementation sequential and deterministic. Parallel range workers need per-segment durable checkpoints, validator consistency and a defined merge/verification stage.
- Benchmark reports and declared device requirements are hypotheses until reproduced on the target OnePlus 13 / Android 16 hardware.


## Independent Android agent and transfer-engine comparisons — 2026-11-27 (continued)

The next 15 community repositories were reviewed for Android GUI-agent boundaries, local-model lifecycle, transfer recovery, execution ownership and action verification. They are research references only; SAHAB does not add their dependencies or copy their code.

234. [Open Horizon](https://github.com/XYETHER/Open-Horizon) — local Android agent with a pinned GGUF runtime, resumable checksum-verified model retrieval and a restricted app-owned workspace; compare model provenance and workspace capability boundaries.
235. [PrismLocal](https://github.com/gthgomez/PrismLocal) — local GGUF runtime with foreground service, JNI bridge, RAG and runtime resource governors; compare process ownership and model/runtime separation.
236. [MobileCore](https://github.com/Harzva/mobilecore) — Android GGUF runtime, device-aware recommendations and measured benchmark reporting; compare evidence-based model fit instead of relying on file size.
237. [Sibi Download Manager](https://github.com/espitman/sibi-download-manager) — Android Kotlin downloader with versioned SQLite metadata, bounded redirects, temporary files, queueing and retry controls; compare persistent state and destination reservation.
238. [PocketLLM Lite](https://github.com/PocketLLM/pocketllm-lite) — local-first Android model catalog, verified downloads, voice/OCR packs and an explicit network policy gateway; compare provenance and network visibility.
239. [Locus](https://github.com/springmusk026/locus) — Android local-first agent with selectable model/runtime setup and checksum/signing-aware app update checks; compare trust boundaries for downloadable artifacts.
240. [LLMobi](https://github.com/12ziyad/llmobi) — Android local-model catalog with direct publisher-hosted weight downloads and per-model licensing; compare metadata-only catalogs and license separation.
241. [OnDevice LLM](https://github.com/sebytzr16/on-device-llm) — Android/Windows local assistant with on-device voice, multiple agents and explicit network-use boundaries; compare modality/runtime capability gating.
242. [Android Use](https://github.com/j0taaa/android-use) — native phone agent with sequential service ownership, structured observations, target revalidation and a durable action journal; compare action lifecycle and replay prevention.
243. [OpenPhoneUse](https://github.com/joungminsung/OpenPhoneUse) — Android Accessibility + screenshot agent with confirmation gates for payments, deletion and sending; compare high-risk action confirmation and mixed visual/semantic targeting.
244. [Omni](https://github.com/stevancarlon/omni) — experimental Android computer-use agent using Accessibility with a self-hostable backend; compare screen-to-action feedback loops and backend boundary.
245. [MagicPhone](https://github.com/fazakis/magicphone) — Android assistant with app allowlists, approvals, deterministic practice mode and app-specific playbooks; compare policy enforcement outside model output.
246. [Closepaw](https://github.com/imoonkey/closepaw) — open-source Android phone-use agent; compare task execution and device-control workflow structure.
247. [android-agent](https://github.com/Fox-Islam/android-agent) — Accessibility-based on-device Android agent with stepwise task execution and explicit limitations around secure screens and permission dialogs; compare fail-closed capability reporting.
248. [PhoneClaw](https://github.com/meikis/phoneclaw-v2) — early Android phone agent with staged Accessibility tools and explicit feature status; compare capability maturity labels and avoiding claims for unfinished actions.

### Design decisions informed by this comparison

- Startup recovery now claims an interrupted SQLite row with compare-and-set before it mutates the partial file. This prevents a stale worker from successfully committing progress after recovery has claimed the record.
- The scheduler runs once per app process on a dedicated background thread; SHA-256 over a large final asset never runs on the UI thread.
- A final file is accepted only after exact size and SHA-256 checks, and only a READY_TO_INSTALL row can be reported as final-ready. Runtime activation remains a separate operation.
- Invalid final files and state/file contradictions are surfaced for manual review; recovery does not silently delete them.
- Model downloads, runtime activation and model-generated Android actions remain separate trust boundaries.


## Independent Android transfer and phone-agent repositories — 2026-11-27 (bounded checkpoint design)

The following 15 additional community repositories were reviewed for durable streaming, byte-range resume, Android agent orchestration, semantic UI targeting, reflection, and tool safety. These are comparison sources, not dependencies; repository claims are not treated as verified behavior until independently tested.

249. [SteadyFetch](https://github.com/void-memories/SteadyFetch) — Kotlin Android transfer SDK describing resumable chunks, process-death recovery, storage checks and checksums; compare checkpoint ownership and error propagation.
250. [MobileUse](https://github.com/MadeAgents/mobile-use) — multimodal Android GUI agent with hierarchical reflection, proactive exploration and benchmark assets; compare long-horizon recovery and evaluation design.
251. [Tug Android](https://github.com/nanio-dev/Tug-Android) — Android download manager and reusable Kotlin core with HTTP range resume and background transfer; compare reusable transport boundaries.
252. [OpenDroid](https://github.com/JMAN730/opendroid) — self-planning Android assistant with Accessibility-driven automation; compare plan ownership and action execution boundaries.
253. [OAssist](https://github.com/outsidepro-arts/OAssist) — Kotlin/Compose Android assistant with on-device tools, Accessibility-first interaction and optional MCP; compare capability exposure and permission boundaries.
254. [Open Jarvis](https://github.com/tokenarc/open-jarvis) — Android voice agent describing OCR, app chaining, pattern learning and a self-healing executor; compare failure diagnosis while requiring independent evidence for each claimed feature.
255. [Nimbus](https://github.com/giovanniandreuzza/Nimbus) — Kotlin Multiplatform download manager separating persisted transfer state/retry policy from pluggable byte transports; compare transport-independent state-machine design.
256. [JARVIS](https://github.com/ansaribilal14/jarvis) — local-first Android phone agent describing observe/plan/act/verify/replan loops; compare evidence-driven task completion and recovery.
257. [droid-mcp](https://github.com/stixez/droid-mcp) — Android accessibility/MCP tool surface with on-device approvals; compare least-authority tool exposure and human confirmation.
258. [OpenTasker](https://github.com/SysAdminDoc/OpenTasker) — local-first Android automation with readable rules and permission gates; compare deterministic automation and privacy-first defaults.
259. [PokeClaw](https://github.com/agents-io/PokeClaw) — on-device Android phone agent using LiteRT/Gemma; compare model/runtime constraints and device-local inference.
260. [clickclickclick](https://github.com/instavm/clickclickclick) — Android and desktop computer-use automation with pluggable model providers; compare platform adapters and action-loop separation.
261. [agent-vscreen](https://github.com/kilolonion/agent-vscreen) — Android virtual-display bridge for agents through Shizuku/root; compare the limits and trust assumptions of background-screen control.
262. [relaykite](https://github.com/Stervakim/relaykite) — Android/Windows agent integration using a private MCP relay; compare remote-control trust boundaries and local execution ownership.
263. [MobileAgent](https://github.com/Bilal140202/MobileAgent) — native Kotlin Accessibility agent with structured actions and multi-step screen interaction; compare typed action contracts and screen-observation loops.

### Decisions adopted for the next transfer increment

- Extend the existing single-file append primitive with a byte ceiling so one HTTP response can be consumed in bounded slices without reading into the next checkpoint.
- Each slice must sync the partial file before the caller persists its new byte offset with SQLite compare-and-set. If the CAS loses to pause/cancel/recovery, reconcile the file back to the winning database checkpoint before another write.
- Keep one sequential writer. Parallel segments remain out of scope until the database can persist independent range identities, validators and committed offsets.
- Preserve the existing manifest-size guard, exact response-length validation, identity content encoding, strong validator requirements and final SHA-256 gate.
- The HTTP transport is not yet enabled. HTTPS-only URL/redirect handling, credential stripping on origin changes, bounded retry policy, cancellation and response-policy integration still need a separately reviewed implementation.
- No dependency was added and no build, unit test, lint, GitHub Actions run or device test was started in this increment.


## Independent Android agent and transfer-core references — 2026-11-28 (CAS checkpoint writer)

The next 15 community repositories were inspected at their README/source-entry level for accessibility-driven phone control, native agent loops, local execution, typed tool boundaries, and reusable download-core design. They are independent research references, not adopted dependencies; maturity, security and device compatibility remain unverified unless separately tested.

264. [OpenGUI](https://github.com/Core-Mate/OpenGUI) — Android mobile GUI-agent framework for observing and operating real app interfaces; compare the separation between screen observation and action execution.
265. [AURA Android Use](https://github.com/Dinesh210805/aura-android-use) — native phone-use agent with Accessibility, MCP and local phone execution; compare sequential action ownership and remote-client boundaries.
266. [DroidPilot](https://github.com/youichi-uda/droidpilot) — Kotlin Accessibility + MCP automation with structured UI-tree targeting and gestures; compare semantic targeting versus coordinate-only actions.
267. [Juyu Phone Agent](https://github.com/goehou/Juyu-phone-agent) — Kotlin Android agent using an iterative tool-calling loop, Accessibility and screenshots; compare result feedback and OEM lifecycle handling.
268. [Droid](https://github.com/Zfinix/droid) — Android phone agent supporting multiple model/agent providers and local phone interaction; compare provider-neutral capability interfaces.
269. [DroidBridge](https://github.com/zephyr7030/DroidBridge) — on-device Android MCP server with scheduled automations; compare local service ownership and externally exposed action scope.
270. [Momoding](https://github.com/1zhangyy1/momoding) — Android personal agent that creates reusable mini-apps and scripts, with explicit confirmation for sensitive system actions; compare bounded learning and script reuse gates.
271. [See on Phone](https://github.com/SAOS-3624/see-on-phone) — local Android assistant with on-demand camera observation, speech and file workspace; compare least-privilege sensor activation and observation lifetime.
272. [MobileMCP](https://github.com/Magi-Labs/mobilemcp) — Accessibility-based Android app plus WebSocket/MCP hub and scripted device verification; compare execution policy and device-side observability.
273. [Pony](https://github.com/oroplex/pony) — Android phone-control harness with UI-tree reading, screenshots and gesture dispatch; compare model/provider separation from device-side controls.
274. [AndroidClaw](https://github.com/xiuqianli1996/androidclaw) — Android-native agent with snapshot-first UI understanding, tool calling and task memory; compare structured observations and tool execution boundaries.
275. [Android Agent Bridge](https://github.com/Rudrasamadhiya/android-agent-bridge) — Android phone bridge exposing typed tools to external agents; compare explicit capability surfaces and connection lifecycle.
276. [AppClaw](https://github.com/appclawhq/AppClaw) — cross-platform natural-language mobile automation runner; compare task decomposition and step-by-step completion reporting.
277. [TopoClaw](https://github.com/MadeAgents/TopoClaw) — Android/Windows assistant with mobile-use, computer-use and customizable skills; compare cross-device orchestration while keeping SAHAB's Android executor authoritative.
278. [connecttag downloader](https://github.com/connecttag/downloader) — reusable Android download-service abstraction backed by OkHttp/coroutines, with explicit status models and separation from app-specific scheduling; compare transport abstraction and failure-state modeling.

### Checkpoint-writer decisions

- Add a dedicated sequential checkpoint coordinator between the HTTP response stream and the existing file/SQLite stores.
- Re-read the current versioned row before writing; reject stale caller snapshots before touching the file.
- Serialize writers per transfer within the app process, then reconcile any existing uncommitted tail to the authoritative SQLite offset.
- Write at most one bounded slice, sync the partial file, then CAS the new progress record before reading the next slice.
- If CAS loses to pause/cancel/recovery, stop immediately and reconcile the partial file to the winning row. A short physical file or missing winning row is surfaced as manual review; never guess or replay.
- The coordinator deliberately documents a single-process owner. SQLite CAS alone is not a cross-process file lock; multi-process writers remain unsupported.
- The caller remains responsible for checking the total response byte count against ModelAssetTransferPolicy and for closing the stream. The coordinator does not make an HTTP request and does not claim that transport is implemented.
- No new dependency was added. No Gradle build, tests, lint, GitHub Actions or device test was run.


## Independent HTTP-transfer, checksum and Android-agent references — 2026-11-28 (HTTPS transport)

The following 15 additional community repositories were inspected at their README/source-entry level. They inform transport validation, checksum boundaries, accessibility-tree execution, action verification, and reproducible evaluation. They are research references only; no dependency or copied implementation was adopted.

279. [android-agent-mcp — baiamansama](https://github.com/baiamansama/android-agent-mcp) — in-process Android accessibility tree, node actions and post-action verification; compare evidence-driven UI execution.
280. [mobile-use-mcp](https://github.com/NeoAgentman/mobile-use-mcp) — device selection, screenshots, paginated UI hierarchy, validated gestures and bounded video capture; compare explicit device/session lifecycle.
281. [Phone-MCP](https://github.com/Mirochill/Phone-MCP) — independent app sessions, conditional plans, transfer of local files and documented verification limits; compare task completion vs plan completion.
282. [Android Agent MCP — EF-Code](https://github.com/EF-Code/android-agent-mcp) — authorized-device control, semantic selectors, bounded diagnostics and evidence sessions; compare testable adapters and reversible controls.
283. [Thumbs](https://github.com/nbitslabs/thumbs) — on-device accessibility, input-method Unicode entry and authenticated MCP transport; compare local service exposure and permission boundaries.
284. [Ultra-Agent](https://github.com/dafarusd/Ultra-Agent) — Kotlin Android agent with on-device inference and a device-side destructive-action policy gate; compare separation of model proposal from action authorization.
285. [mobile-agent](https://github.com/gesposito/mobile-agent) — live screen/accessibility mirrors and settle checks for mobile agents; compare observation freshness and latency-aware verification.
286. [AndroidAgentBridge](https://github.com/pluginslab/android-agent-bridge) — on-device Ktor/MCP bridge with accessibility-driven UI actions; compare local endpoint authentication and service ownership.
287. [MCP Phone Use](https://github.com/nic01asFr/MCP-Phone-Use) — self-hosted Android perception/action relay with UI-tree and screenshot tools; compare explicit relay ownership and action surface.
288. [MobileClaw](https://github.com/kevinmetten/metten.ai) — native Android phone operator with observe/reason/act/verify and durable task context; compare bounded action loops and honest result states.
289. [DigiWorld](https://github.com/facebookresearch/digiworld) — reproducible Android app task benchmark with programmatic completion verifiers; compare deterministic test scenarios and state-based scoring.
290. [File Downloader Library](https://github.com/Suman942/file-downloader) — Kotlin/HttpURLConnection downloader with Range resume, pause/cancel and progress callbacks; compare stream ownership and cancellation contracts.
291. [HashPony for Android](https://github.com/norsehorse-dev/HashPonyAndroid) — offline checksum verification and SHA-256 sum handling; compare independent digest verification and least-permission design.
292. [AndroidHarness](https://github.com/Sanuu7/AndroidHarness) — native Android coding agent with inspectable tool calls, file operations and test workflows; compare auditability of tool execution.
293. [TouchPilot](https://github.com/touchpilot/touchpilot) — local-first Android agent runtime with typed permissioned tools and audit logs; compare explicit capability and approval models.

### HTTPS transport implementation notes

- The new `ModelAssetHttpTransport` uses the platform `HttpsURLConnection` adapter; no OkHttp, downloader SDK, or other dependency was added.
- Redirects are manual and bounded (default 5, maximum configurable 10). Every redirect target is re-parsed and must remain HTTPS, have a host, and contain neither user-info nor a fragment. Automatic redirects are disabled.
- Requests use explicit connect/read timeouts, disabled caches, `Accept-Encoding: identity`, and only internally generated GET/Range/If-Range headers. The transport accepts no caller-supplied Authorization, Cookie, proxy credentials, or arbitrary request headers; it explicitly sends an empty Cookie header.
- Strong ETags and RFC-1123-shaped Last-Modified values are validated before use as If-Range headers; CR/LF injection and malformed validators are rejected.
- Response status, Content-Length, Content-Range, ETag/Last-Modified and Content-Encoding pass through the existing pure ModelAssetTransferPolicy before the body is opened.
- A bounded input wrapper limits bytes offered to the checkpoint writer. The transport separately detects short and overlong bodies and reports stable reason codes. The checkpoint writer commits each synced slice through SQLite CAS. On the first accepted full response, a valid strong ETag or Last-Modified validator is now persisted with CAS before the first body byte, so a later interrupted transfer can issue If-Range even without a separate metadata probe.
- One invocation handles one HTTP response. A caller must issue another request using the returned latest checkpoint after PARTIAL_RESPONSE_COMMITTED. Retry/backoff, Retry-After, lifecycle scheduling, state transitions on failures, and automatic restart-from-zero orchestration are not implemented yet.
- A body/storage IOException is surfaced separately from connection-establishment failure; no exception message, URL, query string, or response body is logged.
- JVM test source now covers full 200 transfer, exact 206 resume, HTTPS downgrade rejection, malformed Content-Length rejection, and overlong response detection. These tests have not been executed.
- No build, test, lint, GitHub Actions, live network request or device validation was run in this increment.


## Independent download engines and on-device agent references — 2026-11-28 (coordinator/retry/cancel)

The following 15 repositories were newly inspected at README level and checked against the existing index to avoid duplicate entries. They are comparative references, not dependencies. Older or small repositories are retained as historical design examples, not endorsements of production readiness.

294. [Fetch](https://github.com/tonyofrancis/Fetch) — Android download manager with persistent requests, pause/resume, retries, grouping and pluggable HTTP downloaders; compare queue/state ownership and downloader adapters.
295. [FileDownloader](https://github.com/lingochamp/FileDownloader) — multi-task Android download engine; compare task scheduling, per-task progress and file/network separation.
296. [OkDownload](https://github.com/lingochamp/okdownload) — modular reliable Android download engine; compare block/task boundaries and storage/network abstractions.
297. [RxDownload](https://github.com/ssseasonnn/RxDownload) — Kotlin/RxJava multi-thread downloader; compare progress observability and range scheduling, while avoiding its older Rx-specific coupling.
298. [Android-Download-Component](https://github.com/xckevin/Android-Download-Component) — small HTTP(S) download component with pause/resume/cancel and observer-style progress; compare the minimal transport/control API.
299. [Download Navi](https://github.com/TachibanaGeneralLaboratories/download-navi) — open-source Android download manager with hash calculation, background tasks, parallel parts and power/network controls; compare integrity checks and battery-aware scheduling.
300. [PRDownloader](https://github.com/amitshekhariitbhu/PRDownloader) — Android pause/resume downloader; compare simple task APIs and failure callbacks, not its older dependency assumptions.
301. [Umeng Android Download Manager](https://github.com/umeng/android_download_manager) — historical Android multi-thread/broken-point-resume implementation; use only for protocol and segmented-file study, not modern platform lifecycle guidance.
302. [Android-Download-Manager by eriffanani](https://github.com/eriffanani/Android-Download-Manager) — compact Android/Kotlin downloader library; compare the small public API surface and implementation size.
303. [FT Downloader](https://github.com/Foysalofficial/FT-Downloader) — Android pause/resume/cancel downloader with callbacks; README reuses PRDownloader artwork, so treat implementation independence and code provenance as unverified until source diff review.
304. [Maglev](https://github.com/Kaos599/Maglev) — open-source Android download/torrent client; compare user-visible download state, transfer controls and integrity UX, not its unrelated torrent/media features.
305. [Hey Mike](https://github.com/Yoni-Raich/hey-mike) — Android on-device phone agent with visible task execution; compare interruption controls and transparent task progress.
306. [PocketPilot](https://github.com/muhammadusama96/PocketPilot) — on-device-first Android agent; compare local privacy boundary and task memory claims against concrete source behavior.
307. [Stitch](https://github.com/thekhalidsha/stitch) — Android assistant that operates the phone through natural-language tasks; compare agent orchestration and user-facing control.
308. [codai phone](https://github.com/codai-ro/codai-phone) — Android phone-use assistant; compare cross-app task framing and execution architecture.

### Coordinator implementation notes

- Added `ModelAssetCancellationToken`: cancellation listeners are race-safe and invoked once; the active HTTPS connection registers `disconnect()` so a blocked body read can be interrupted without interrupting an unrelated thread.
- Added `ModelAssetTransferCoordinator`: one owner drives sequential range requests from the latest SQLite revision, handles a 200/206 response, and never starts a second writer from a stale checkpoint.
- HTTP 408, 429 and 5xx are retryable; connection/read interruptions and truncated response bodies are retryable. Retry-After accepts bounded delta-seconds or an RFC-1123 date; otherwise an exponential delay is used (default 1s, 2s, 4s; three retries, max backoff 30s).
- HTTP 416, changed validators, ignored ranges and changed remote sizes trigger a CAS reset to PROBING, truncate/delete the old partial file, then restart with a fresh full GET. This is a safe full-body restart, not a HEAD probe. Restarts are capped at two per coordinator run, and the total HTTP request budget defaults to 8,192 (configurable up to 65,536), preventing a validator-less or pathological server from creating an unbounded loop.
- Cooperative cancellation pauses and reconciles the partial file to the last durable SQLite offset. Explicit `cancel()` transitions to CANCELLED and deletes the partial file; it accepts the same cancellation token so the active connection can be disconnected first. Cleanup failures are reported as manual-review states rather than claimed as successful deletion.
- A recoverable writer CAS conflict is reconciled to the winning SQLite checkpoint and may continue from that current offset; unsafe/shorter-than-checkpoint conflicts stop for manual review instead of marking a recoverable transfer FAILED.
- After the full expected byte count is committed, the coordinator transitions to VERIFYING, recalculates SHA-256 from the private partial file, and only then commits READY_TO_INSTALL. It does not promote or activate the asset.
- Test source covers Retry-After seconds/date, retry after a truncated response, HTTP 416 reset/restart, explicit cancellation, cancellation of an opened connection, and SHA-256 gating. Tests have not been run.
- Remaining gaps: durable scheduler/foreground user-initiated transfer integration, redirect loop/limit tests, timeout/disk-full/process-death tests, cancellation during a live multi-checkpoint stream with real storage, and device acceptance.


## Independent transfer, Android lifecycle and local-network engineering references — 2026-11-28 (execution-owner review)

The following 15 additional repositories were inspected at README/project-entry level. They are community projects and comparative leads, not adopted dependencies or proof of production readiness. Licensing, source provenance, maintenance, security and device behavior must be independently reviewed before reuse.

309. [KDown](https://github.com/zacharee/KDown) — Kotlin Multiplatform segmented download manager with queueing, scheduling, retries and pluggable source/storage/HTTP adapters; compare engine/adapter boundaries.
310. [VideoDownloader](https://github.com/NFSAWAN/VideoDownloader) — Kotlin/Compose download app with Clean Architecture, foreground notifications and SAF-backed history; compare lifecycle and storage boundaries. Its GPL-3.0 licensing is a reuse constraint, not a dependency recommendation.
311. [File Download Service](https://github.com/naumanmir/filedownloadservice) — Kotlin Android background service with notifications; retain as a historical service-lifecycle example and re-check its legacy storage assumptions.
312. [Linkit](https://github.com/kalki-kgp/Linkit) — Android/macOS local file and text handoff; compare share-intent boundaries and explicit non-resumable transfer tradeoffs.
313. [tFileTransfer](https://github.com/Tans5/tFileTransfer) — Android LAN/Wi-Fi Direct file transfer using TCP/UDP and Kotlin coroutines; compare network session ownership and peer lifecycle.
314. [LibreDrop](https://github.com/PolskieWin/libredrop) — Rust/Kotlin local transfer engine with SHA-256 framed acknowledgements and Android foreground service; compare integrity framing and receiver acknowledgements.
315. [LocalSend Kotlin](https://github.com/mouse233/localsend-kotlin) — unofficial Kotlin LocalSend client with TLS fingerprinting, PIN authentication, checksums and foreground transfer; compare peer identity and device compatibility claims.
316. [DropZoneKotlin](https://github.com/imilisav/DropZoneKotlin) — Kotlin Android Bluetooth peer-to-peer transfer example; compare peer discovery, socket lifecycle and cancellation.
317. [QRServ](https://github.com/uintdev/qrserv) — native Kotlin/Compose local HTTP file server with QR/share-intent workflow; compare simple local-transfer UX and server exposure.
318. [WiFiDirectFileTransfer-Kotlin](https://github.com/dawidolko/WiFiDirectFileTransfer-Kotlin) — Wi-Fi Direct sender/receiver using sockets, transfer history and trusted devices; compare connection-state recovery and battery preflight.
319. [ZipShare](https://github.com/JainavAgarwal/File-Transfer) — Kotlin/Ktor local file server with foreground service and browser-based upload/download; compare server lifecycle and local-network exposure.
320. [Klardrop](https://github.com/carlonzo/klardrop) — Kotlin Multiplatform nearby sharing over local network/Bluetooth; compare cross-platform transport separation and discovery lifecycle.
321. [go-sling](https://github.com/pepperonas/go-sling) — LAN peer-to-peer transfer with native Android foreground auto-receiver and SHA-256 integrity; compare unattended receive policy and integrity verification.
322. [Hound](https://github.com/straylabs/Hound) — Android LAN file server/client with foreground service and browser upload/download; compare local-server authentication and lifecycle controls.
323. [RelayPony](https://github.com/norsehorse-dev/RelayPonyAndroid) — encrypted Android peer-to-peer transfer with QR-pinned identity, retry/backoff and protocol versioning; compare secure peer identity and resumable session design.

### Findings applied to SAHAB's execution-owner review

- Separate the byte-transfer engine from Android scheduling. A scheduler must not own or duplicate the SQLite/file checkpoint state machine.
- Keep signed URLs, cookies, bearer tokens and other source credentials out of WorkManager input, JobScheduler extras, notifications, logs and the transfer metadata database. Resolve the source from a trusted manifest/source provider at execution time and keep it ephemeral.
- A foreground notification must expose an honest pause/cancel state; cancellation must reach the active socket and then reconcile the partial file to the last durable SQLite revision.
- Local-network P2P projects are useful for service lifecycle, identity and checksum patterns, but their transfer protocols are not interchangeable with SAHAB's HTTPS model-asset transport.
- Do not copy downloader libraries into SAHAB solely to obtain a scheduler. Keep the existing HTTPS/SQLite/file-store implementation as the transfer engine and select the platform execution API separately.


## Independent local-model catalog, download and Android runtime references — 2026-11-28 (trusted source resolver)

The following 15 additional GitHub projects were checked against the existing index and inspected at repository/README level. They are external comparison sources, not dependencies copied into SAHAB. Several are early-stage or forks; the notes preserve those limits. Two entries (MNN and ExecuTorch) are upstream runtime codebases included only for runtime contract comparison, not as unofficial app implementations.

329. [android-local / Pocket LLM](https://github.com/asmutil/android-local) — Android model manager with downloadable LiteRT/ONNX variants, custom model import and local serving; compare artifact-format metadata and private model storage.
330. [Solus](https://github.com/ShounakPatra/Solus) — Android local AI supporting multiple model formats, model import and checksum-aware selection; compare runtime adapters and model activation boundaries.
331. [AndroidCraft](https://github.com/Ishuin/AndroidCraft) — Android generative AI app with a curated `ModelCatalog`, direct model downloads and RAM-based recommendations; compare qualification and fit-before-download policy.
332. [Local LLMs on Android](https://github.com/dineshsoudagar/local-llms-on-android) — Android model manager for ONNX/LiteRT with download, switch and custom import; compare format-aware registry and optional modality support.
333. [Local-LLM](https://github.com/Leo00703/Local-LLM) — Android llama.cpp app that can also connect to Ollama/LM Studio; compare strict separation between local and remote inference providers. The README identifies it as a fork, so upstream lineage matters.
334. [NanoMind](https://github.com/Minhajul-Mahib/nanomind) — early-stage low-memory local AI project; Android APK/model browser remains marked in progress, so use only as an exploratory idea, not a proven implementation.
335. [Android LLM Standalone](https://github.com/Antonius74/android-llm-standalone) — minimal Kotlin/Compose GGUF application downloading and running a local Gemma model; compare the smallest model download/load workflow.
336. [OfflineLLM fork](https://github.com/smackypants/OfflineLLM-fork) — Android local model app documenting SHA-256 checksums and model import; fork lineage and release provenance need independent review before borrowing patterns.
337. [Saient Mobile](https://github.com/SaientAI/saient) — local-first mobile AI with a downloadable model catalog, offline fallback, device-aware sizing and app-private model storage; compare catalog fallback behavior.
338. [Warped](https://github.com/cotizcesar/warped) — Android local/remote LLM client with static model allowlist, download pause/resume/cancel and capability badges; compare allowlist-driven model capabilities.
339. [PocketLM](https://github.com/shashikant-io/PocketLM) — Flutter Android local-model browser/downloader with GGUF inference; compare cross-platform catalog and transfer-state presentation.
340. [LocalChat](https://github.com/NeuroMarshal/LocalChat) — Android LiteRT-LM assistant with local tools and document RAG; compare runtime provider isolation from agent tool execution.
341. [MakdroidHarness](https://github.com/mrmakrider/MakdroidHarness) — Android coding agent with local model downloads/import, on-device safetensors conversion and RAM/storage checks; compare import validation and resource preflight.
342. [MNN](https://github.com/alibaba/MNN) — mobile inference framework with Android examples and conversion/runtime APIs; upstream code reference for runtime compatibility and memory planning, not an app dependency recommendation.
343. [ExecuTorch](https://github.com/pytorch/executorch) — mobile inference runtime with Android examples and packaged artifact formats; upstream code reference for model/runtime compatibility contracts, not an adopted dependency.

### Findings applied to the SAHAB source-resolution boundary

- A catalog entry is not trusted merely because it parses as JSON or uses HTTPS. Its exact bytes must match a digest supplied by a trust root outside that catalog.
- Transfer resolution must match the immutable tuple `assetId + version + byteLength + SHA-256`; a URL match alone is insufficient.
- Source hosts are exact allowlist entries, not suffix/wildcard matches. The same allowlist must constrain every redirect hop, not just the first URL.
- Signed query parameters may be necessary for CDN delivery, but the resolved URL remains in memory only for the active transfer. Never persist it in SQLite, JobInfo, notifications or logs.
- Keep runtime format/capability claims distinct from file integrity: a matching SHA-256 proves byte identity, not that the model is compatible, safe to load, licensed for the intended use, or within device RAM.


## OnePlus / OxygenOS and independent Android automation source review — 2026-11-28

This pass deliberately separates OEM-specific implementation evidence from portable Android patterns. The sources below are research targets, not dependencies. A repository search result establishes that a repository exists; it does not establish that its implementation is mature, safe, licensed for reuse, or compatible with SAHAB.

### OnePlus / OxygenOS community implementations

85. [Oxygen Customizer](https://github.com/DHD2280/Oxygen-Customizer) — community OxygenOS customizer. README and project site describe System UI, launcher, notifications, gestures, and feature-specific toggles. Its Root + LSPosed requirement is a hard boundary: study feature decomposition and OEM-version gating, but do not transplant its privileged hooks into SAHAB.
86. [OnePlusPlusLauncher](https://github.com/oenderg/OnePlusPlusLauncher) — focused libxposed module for OnePlus System Launcher. README specifies a narrow launcher build target and describes search autofocus, Enter-to-launch, fuzzy matching, and independent toggles. Study exact-version guards, preservation of native ranking/aliases, and keyboard focus handling; SAHAB must use public Android APIs and graceful fallback.
87. [OPLongshotXposed](https://github.com/Noisyfox/OPLongshotXposed) — legacy Xposed extension for OnePlus Longshot screenshot behavior. Historical compatibility example only; do not reuse without current API and license review.
88. [OnePlusExtension](https://github.com/ttimasdf/OnePlusExtension) — older OxygenOS/HydrogenOS feature-extension project covering call recording, SMS classification and caller identification. Treat as legacy OEM integration evidence; its extracted companion APK dependencies and privileged assumptions are not suitable for direct adoption.
89. [OS Updater](https://github.com/oxygen-updater/os-updater) — independent OPPO/OnePlus/realme update client. README distinguishes official distribution channels and identical source commits; useful for release provenance, device targeting and update-state UX, not as a source of firmware payloads.
90. [OnePlus build properties](https://github.com/oxygen-updater/build-props) — community-maintained build.prop/getprop snapshots by device and region. Useful for building a read-only OEM/device compatibility matrix; never treat a property string alone as proof that a hidden system API is available.

### Independent Android interaction and automation implementations

91. [OpenRing](https://github.com/SunZhi-Will/OpenRing) — Kotlin on-device RPA built around AccessibilityService, with optional cloud or local model paths. README describes a no-root, no-PC execution model; inspect bounded workflows, local execution and explicit distinction between automation runtime and model provider.
92. [OpenDroid](https://github.com/JMAN730/opendroid) — open-source autonomous Android agent. Repository README was inspected as a candidate; implementation maturity and real-device behavior still require code-level review.
93. [Automatist Android](https://github.com/atj393/automatist-android) — mobile-first AI automation app with Kotlin/Compose and an Android 8+ target stated in its README. Compare how it packages phone-side workflows and exposes setup/permission requirements.
94. [OpenTasker](https://github.com/SysAdminDoc/OpenTasker) — local-first Android automation project. Public project description emphasizes rule-based automation and encrypted local storage; inspect its task/context model and permission-minimizing approach before any reuse.
95. [AutoInteraction Library](https://github.com/littleRich/AutoInteraction-Library) — candidate interaction abstraction/library discovered through GitHub repository search. Treat as an unreviewed lead until source files, license and maintenance are inspected.
96. [VoiceTrigger](https://github.com/w568w/VoiceTrigger) — candidate voice-trigger implementation discovered through repository search. Review microphone lifecycle, wake/trigger policy, battery use and user-visible recording indicators before considering any pattern.
97. [Android automation demo](https://github.com/Vampire427/android-automation-demo) — small sample candidate for comparing Android automation primitives; sample code is not production evidence.
98. [Android accessibility automation](https://github.com/cal-ass/android-accessibility-automation) — candidate AccessibilityService automation repository discovered through GitHub search; inspect event filtering, stale-node handling and action verification before reuse.
99. [OpenClaw Android](https://github.com/8crsk/openclaw-android) — Android agent candidate discovered through repository search; inspect execution boundaries and remote-control/data-flow assumptions before adoption.
100. [Axon](https://github.com/magomedov-dev/axon) — Android automation/agent candidate discovered through repository search; inspect the actual source and license before drawing implementation conclusions.
101. [Auto-clicker](https://github.com/RRNDev/auto-clicker) — candidate automation utility; useful only as a narrow comparison for gesture timing and cancellation, not as a task-planning architecture.

### Engineering findings to carry into SAHAB

- **OEM features are versioned capabilities, not universal Android behavior.** OnePlusPlusLauncher explicitly targets one launcher build. SAHAB should record manufacturer/model/API level and inspect installed package versions, then enable only capabilities whose public contract is confirmed. Unknown or changed versions must fall back to generic AccessibilityService behavior.
- **Do not import root-only customization into an unrooted assistant.** Oxygen Customizer's documented Magisk/KernelSU/APatch + LSPosed requirement means its SystemUI hooks are outside SAHAB's normal permission model. No root request, hidden API hook, SystemUI injection, or boot-time module is justified by this research.
- **Preserve OEM-native search behavior.** The launcher module's fuzzy title matching is additive to OnePlus aliases, pinyin and native ranking. SAHAB's app resolution should similarly rank package/activity evidence and user aliases without replacing verified system resolution with a brittle hard-coded list.
- **Make interaction affordances independently controllable.** Feature-specific toggles are preferable to a single opaque “enhanced mode”; SAHAB should expose independent opt-ins for optional overlay, OCR fallback, learned shortcuts and automation continuation.
- **Treat automation as an evidence loop.** OpenRing and the other agent candidates are prompts for reviewing observe → resolve → act → wait → reacquire → verify. Dispatch acceptance is not proof of completion; a stale AccessibilityNodeInfo must not be reused after a window or generation change.
- **Keep voice capture lifecycle separate from task execution.** A voice-trigger source is not proof that always-on microphone capture is safe or battery-efficient. SAHAB must preserve explicit listening state, cancellation and OS-visible microphone behavior.
- **Use build properties only as diagnostics.** A collected getprop value can help classify a device/ROM but cannot authorize a privileged operation or prove a component exists.
- **No source is copied into SAHAB in this pass.** The next implementation should be based on a specific inspected call path, compatible license, tests and a public Android API—not on a README feature list.

### Review status

- README/source-level review completed for Oxygen Customizer, OnePlusPlusLauncher, OS Updater, build-props, OPLongshotXposed, OnePlusExtension, OpenRing, OpenDroid and Automatist Android.
- OpenTasker and the remaining automation candidates are recorded as discovery leads where this pass did not establish a complete source review. They must not be cited as implementation proof.
- No dependency, root requirement, hidden API, Xposed hook, firmware payload or third-party binary was added to SAHAB.

## OxygenOS 16 launcher search source inspection — 2026-11-28

344. [OnePlus Search Enhancer](https://github.com/zhangbaoshengrio/OnePlusSearchEnhancer) — OxygenOS 16 / OnePlus System Launcher 16.4.15 (`com.android.launcher`) LSPosed module. Source files inspected: `SearchResultHook.kt`, `EnterKeyLaunchHook.kt`, and `SearchHistoryManager.kt`. The ranking implementation orders exact title, prefix, substring, then ordered subsequence; it also caps results. The Enter-key hook documents the OEM-specific listener replacement and a fallback from the native highlighted-item path to the first result's launch intent. This is strong implementation evidence but depends on version-sensitive private reflection and root/LSPosed.
345. [OnePlusPlusLauncher OOS16 adaptation](https://github.com/zhangbaoshengrio/OnePlusPlusLauncher-OOS16) — candidate OxygenOS 16 adaptation of the earlier OnePlusPlusLauncher, targeting a specific launcher build. Treat as compatibility evidence only; do not assume the target package/build matches another OnePlus device.

### Code-derived implementation transfer

- Ported only the pure search-ranking concept to SAHAB: deterministic exact/prefix/substring ranking, bounded edit-distance typo tolerance, and a lower-confidence ordered-subsequence fallback.
- SAHAB's ranking remains local and operates on Android's publicly discovered launchable apps; it does not inspect or replace OnePlus launcher internals.
- The upstream module's private hook targets are deliberately not copied. Its README and source comments identify launcher class/method descriptors and anonymous listener class names as version-sensitive; this reinforces fail-closed OEM version gating.
- The source's recent-app history was not copied because SAHAB already has app-focus memory and any additional app-history persistence needs a separate retention/privacy review.