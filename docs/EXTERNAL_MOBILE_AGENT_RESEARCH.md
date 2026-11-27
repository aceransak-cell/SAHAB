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
