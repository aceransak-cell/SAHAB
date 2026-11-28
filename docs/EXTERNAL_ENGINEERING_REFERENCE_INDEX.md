# SAHAB — External Engineering Reference Index

This index records independent, non-primary-source material consulted during SAHAB engineering reviews. These sources supplement—not replace—Android/Kotlin API contracts, repository evidence, reproducible tests, and device validation. Community posts are treated as hypotheses or implementation experience, not authoritative platform guarantees.

## References

1. **Stack Overflow — Accessibility test automation on Android**  
   https://stackoverflow.com/questions/22385953/accessibility-test-automation-on-android  
   Practical discussion of accessibility checks, TalkBack, visual/audio validation, and converting recurring findings into regression tests. Treat answers as community experience.

2. **GitHub — Google Accessibility Test Framework for Android**  
   https://github.com/google/Accessibility-Test-Framework-for-Android  
   Open-source checks over Android View and AccessibilityNodeInfo hierarchies. Useful as a candidate for later test integration; dependency compatibility must be checked before adoption.

3. **Kodeco — Android Accessibility by Tutorials, Testing & Tools**  
   https://assets.koenig.kodeco.com/books/android-accessibility-by-tutorials/v2.0/chapters/3-testing-tools  
   Combines Espresso accessibility checks, Accessibility Scanner, and manual TalkBack review; supports layered validation rather than relying on one scanner.

4. **Microsoft Mobile Engineering on Medium — Android Accessibility: Where to start?**  
   https://medium.com/microsoft-mobile-engineering/android-accessibility-where-to-start-b7875045d9  
   Practical checklist for labels, focus order, scalable text, contrast, and touch target size.

5. **Reddit r/androiddev — Runtime WCAG accessibility scanner discussion**  
   https://www.reddit.com/r/androiddev/comments/1uwaue9/i_built_a_runtime_wcag_accessibility_scanner_for/  
   Community feedback on runtime accessibility scanning and the distinction between semantic-tree checks and black-box screen audits. Anecdotal; verify project claims independently.

6. **Baeldung — Parsing JSON in Kotlin without a data class**  
   https://www.baeldung.com/kotlin/parse-json-without-data-class  
   Explains trade-offs between typed models and dynamic JSON trees. Relevant to defensive parsing of provider-controlled response shapes.

7. **Martin Fowler — Tests as data**  
   https://martinfowler.com/articles/tests-as-data.html  
   Emphasizes human-readable contracts, explicit input/expected-output pairs, and reviewable diffs—useful for SAHAB's action and parser regression fixtures.

8. **DEV Community — Maestro mobile UI testing**  
   https://dev.to/arshtechpro/maestro-mobile-ui-testing-without-the-pain-introduction-1fg8  
   Describes black-box UI journeys, automatic waiting, and retry/re-check behavior. Candidate inspiration for future device-level workflow tests, not a dependency decision.

9. **InfoQ — Mobile engineering coverage**  
   https://www.infoq.com/mobile/news/7/  
   Industry reporting on mobile architecture, on-device ML, and Android development trends. Use as a discovery source; verify technical claims against primary project/API evidence.

10. **Meta Engineering — Android accessibility debugging with Stetho**  
    https://engineering.fb.com/2016/10/17/android/android-accessibility-debugging-with-stetho/  
    Discusses focus navigation and debugging accessibility properties, reinforcing the need to inspect actual focus and spoken order.

11. **ProAndroidDev — Kotlin architecture tests**  
    https://proandroiddev.com/kotlin-architecture-tests-what-they-are-and-why-they-matter-389ce9a1204c  
    Shows how executable architecture rules can detect dependency and boundary regressions that compilation and unit tests alone miss.

12. **Android Weekly — Issue 751**  
    https://digitalocean.androidweekly.net/issues/issue-751  
    Curated independent Android/Kotlin engineering links, including coroutine debugging, Flow pitfalls, and modular architecture.

13. **Square Open Source — Android/Kotlin libraries**  
    https://square.github.io/  
    Maintainer references for OkHttp, Moshi, Retrofit, LeakCanary, and related tools. Consult before considering networking, serialization, or leak-detection changes.

14. **JetBrains Kotlin Blog — Evaluating Kotlin in real projects**  
    https://blog.jetbrains.com/kotlin/2025/10/evaluating-kotlin-in-real-projects/  
    Practical discussion of Kotlin nullability and immutability. Supports explicit nullable boundaries and immutable domain data where compatible with current architecture.

15. **Droidcon Academy — Kotlin testing with Kotest**  
    https://academy.droidcon.com/course/mastering-unit-and-integration-testing-in-kmp-and-cmp-with-kotest  
    Covers unit/integration testing, lifecycle hooks, concurrency, timeouts, and coroutine testing. Use as a technique reference; SAHAB currently retains its existing JUnit setup.

16. **UCI SEAL — Too Much Accessibility is Harmful! (ASE 2022)**  
    https://seal.ics.uci.edu/publications/2022_ASE_Oversight.pdf  
    Researches runtime reachability and actionability verification of Accessibility nodes. Useful as a reminder that a node being present in a hierarchy does not prove an assistive technology can reach or activate it.

17. **UCI SEAL — Latte: Use-Case and Assistive-Service Driven Automated Accessibility Testing (CHI 2021)**  
    https://seal.ics.uci.edu/publications/2021_CHI_Latte.pdf  
    Describes bounded assistive-service-driven execution, interaction limits, and explicit handling of inaccessible steps. Relevant to avoiding unbounded retries and distinguishing attempted actions from completed user-visible steps.

18. **UCI SEAL — Groundhog: An Automated Accessibility Crawler for Mobile Apps (ASE 2022)**  
    https://ics.uci.edu/~seal/publications/2022_ASE_Groundhog.pdf  
    Frames runtime accessibility around locatability and actionability. Useful for keeping target resolution and post-action verification as separate evidence requirements.

## Additional open-source Android agent and test-code repositories

The following 15 repositories/projects are code-discovery references for implementation patterns. They are not dependencies and are not copied into SAHAB. Before reusing any code, inspect the exact source revision, license, dependency tree, security posture and compatibility with SAHAB's Android/API constraints.

19. **Droidrun Mobilerun** — https://github.com/droidrun/mobilerun  
    Native mobile agent framework with accessibility/UI-tree inspection, screenshots, gestures, app launching, reasoning mode and trace output. Compare the observation/action loop and traceability.

20. **MobileUse** — https://github.com/MadeAgents/mobile-use  
    Android GUI agent using ADB, multimodal models, hierarchical reflection and proactive exploration. Compare long-horizon recovery ideas; do not adopt its external runtime as a production dependency.

21. **AndroidWorld** — https://github.com/google-research/android_world  
    Reproducible live-Android benchmark with 116 tasks across 20 apps. Use its task structure and durable reward signals as inspiration for a future SAHAB device acceptance suite.

22. **ARTEMIS** — https://github.com/google/artemis  
    Natural-language Android automation and test workflow repository. Compare deterministic test orchestration and evidence capture; verify benchmark claims independently.

23. **Appium UiAutomator2 Driver** — https://github.com/appium/appium-uiautomator2-driver  
    Black-box Android automation through UI Automator. Useful for future external device tests and selector behavior comparisons.

24. **Google Accessibility Test Framework for Android** — https://github.com/google/Accessibility-Test-Framework-for-Android  
    Checks Android View and AccessibilityNodeInfo hierarchies. Candidate for test-only integration after dependency/API compatibility review.

25. **Droidrun Mobile Harness** — https://github.com/droidrun/mobile-harness  
    Portable operating instructions and mobile-agent evaluation harness. Compare explicit tool contracts, benchmark methodology and human-review boundaries.

26. **Omni Android Agent** — https://github.com/stevancarlon/omni  
    Experimental native Android Accessibility agent with a self-hostable backend. Compare Kotlin-side screen observation and action ownership; audit network/data flow before any reuse.

27. **OMG-Agent** — https://github.com/Safphere/OMG-Agent  
    Mobile GUI agent client using ADB screenshots and model-driven execution. Treat as a desktop/control-plane comparison, not a native SAHAB implementation.

28. **Android Use** — https://github.com/j0taaa/android-use  
    On-device Android agent with Accessibility tools, structured observations, action journaling and pause/stop states. Compare local execution and recovery contracts.

29. **Coati Agent** — https://github.com/coati-os/coati-agent  
    On-device Android agent with task verification and per-app manuals. Compare verified manual learning and explicit unverified outcomes; inspect licensing and source before reuse.

30. **OpenGUI** — https://github.com/Core-Mate/OpenGUI  
    Android GUI agent framework for phone-use and app testing. Compare visible execution, pause/stop controls and multi-step reporting.

31. **MobileClaw / metten.ai** — https://github.com/kevinmetten/metten.ai  
    Android phone operator with skill routing and local/cloud model options. Compare skill boundaries and device-aware execution, not its unrelated provider choices.

32. **OCR UI Automation** — https://github.com/seansong2k/ocr-ui-automation  
    Small Android Accessibility/OCR experiment. Use only as a narrow comparison for OCR-to-node mapping; it is not production evidence.

33. **Awesome Mobile GUI Agents** — https://github.com/dqtz5vpvj9-create/awesome-mobile-gui-agents  
    Curated discovery catalog of mobile GUI agents, runnable implementations and benchmark metadata. Use it to find candidate projects, then verify each repository independently.
## Engineering rules derived for SAHAB

- Parse external JSON as an untrusted boundary: validate required container types, reject responses with no usable model text, tolerate isolated malformed optional entries only when a valid answer remains, and never turn an empty provider response into a successful user-facing answer.
- Keep provider/network parsing separate from UI and action execution. Provider output may propose information; it must not directly authorize Android actions.
- For Accessibility work, validate labels, focus order, touch targets, contrast, and actual user-visible outcomes. Automated hierarchy checks complement but do not replace TalkBack/device review.
- Keep tests behavior-oriented: cover valid, malformed, empty, ambiguous, canceled, and stale-state cases. Test helpers and fixtures must be strong enough to fail when the contract is violated.
- Treat third-party advice as leads. No dependency, permission, platform behavior, or feature is adopted solely because a blog or forum recommends it.

## Evidence boundary

The references above informed review heuristics. They do not prove SAHAB compiles, passes tests, works on a OnePlus device, or has completed any roadmap requirement. Those claims require repository-specific verification and, where applicable, device evidence.
