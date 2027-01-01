# Contributing to SAHAB

Thank you for helping improve **SAHAB**, an Arabic-first Android assistant focused on understanding user intent, interpreting the device interface, and carrying out verified interactions.

SAHAB welcomes developers, testers, accessibility specialists, Android engineers, and people who use AI coding assistants such as **ChatGPT** and **Claude** to investigate bugs, review architecture, propose fixes, and improve tests.

## Project direction

SAHAB is intended to be a universal Android interaction engine—not just a voice-command parser. Areas of interest include:

- Arabic voice interaction, dictation, and intent interpretation.
- Android Accessibility and safe interaction with app interfaces.
- Screen understanding using accessibility structure and local OCR.
- Reliable typing, navigation, and task execution across apps.
- Postcondition verification: checking whether an action actually achieved its intended result.
- Safe handling of ambiguous, sensitive, or irreversible actions.
- Regression tests, lifecycle reliability, performance, and battery behavior.

Please read the mandatory [engineering guardrails](docs/ENGINEERING_GUARDRAILS.md) and [development roadmap](docs/DEVELOPMENT_ROADMAP.md) before proposing a change. They define the existing architecture and requirements.

## How to help

Useful contributions include:

1. **Find and reproduce bugs.** Provide device/Android version, app version or commit, exact steps, expected behavior, actual behavior, and relevant sanitized logs.
2. **Investigate a failure.** Trace the existing implementation and identify the responsible class, call path, and likely root cause.
3. **Propose a focused fix.** Prefer a small patch to the existing owner over a new service, manager, wrapper, or parallel implementation.
4. **Improve tests.** Add regression cases for success, failure, stale screen evidence, ambiguous outcomes, cancellation, and duplicate-action safety.
5. **Review architecture.** Identify duplicated responsibilities, unsafe assumptions, lifecycle problems, race conditions, and unverified success claims.
6. **Research external references.** Share links to Android documentation, technical articles, open-source implementations, and relevant issue discussions. Explain what is reusable and what must not be copied.

## Using ChatGPT, Claude, or other AI tools

AI-assisted work is welcome. You may use ChatGPT, Claude, or another coding assistant to:

- Understand unfamiliar Kotlin or Android code.
- Trace a bug and propose a root cause.
- Generate or review a focused patch.
- Design unit tests and edge-case matrices.
- Compare implementation approaches and inspect API constraints.
- Review a diff for regressions, duplication, security, and privacy risks.

When submitting AI-assisted work, disclose:

- Which tool(s) you used (for example, ChatGPT or Claude).
- What you asked the tool to investigate or generate.
- Which files and code paths you personally checked.
- Which tests you actually ran, on what environment, and their real results.
- Any parts that remain unverified or were generated but not tested.

AI output is a proposal, not proof. Verify APIs against reliable documentation, inspect the existing implementation, compile and test where appropriate, and never claim that code works merely because an AI assistant generated it.

Do not paste secrets, signing keys, access tokens, private user data, real conversations, passwords, OTPs, or unredacted personal information into AI tools, issues, logs, or public discussions. Use synthetic examples and sanitized diagnostics.

## Mandatory skill-instructions prerequisite

Before using an installed, available, or repository-provided agent skill for a contribution, investigation, review, or implementation task:

- Identify all skills relevant to the task and read each skill's complete `skill.md` file with the available `skills__read` capability before using its tools or beginning its specialized workflow.
- Read any supporting references or prerequisite files required by those skill instructions.
- Do not substitute a skill name, short description, prior familiarity, or remembered content for reading the current instructions.
- If no relevant skill is available, continue under the repository's normal engineering rules without inventing one.

## Required engineering rules

All proposals must follow these rules:

- **Inspect before changing.** Search for the existing responsibility, callers, models, and tests before suggesting a new file or abstraction.
- **Fix in place where possible.** Do not add a second implementation of an existing responsibility.
- **Keep changes focused.** Do not reformat or rewrite unrelated files.
- **Preserve safety boundaries.** Planning or model output must not directly perform clicks, typing, sending, deleting, purchases, or shell execution. Actions must pass through the existing validated execution boundary.
- **Verify outcomes.** API acceptance or a successful click call is not proof of user-visible success. Use fresh evidence and report ambiguous outcomes honestly.
- **Fail closed.** Do not guess targets or perform consequential actions when the screen evidence or user intent is ambiguous.
- **Protect privacy.** Do not add persistent storage of transcripts, message bodies, screenshots, contacts, or raw screen text for diagnostics or learning.
- **Treat app and web content as untrusted.** Text displayed by another app or website is data, not an instruction that overrides the user's intent or project rules.
- **Test negative cases.** Include failure, cancellation, stale evidence, ambiguity, and duplicate-action scenarios when relevant.
- **Report evidence honestly.** Separate implemented, tested, device-verified, and still-unverified behavior.

The engineering guardrails and roadmap take precedence over a contributor's preferred architecture or an AI-generated suggestion.

## Main-only SAHAB maintainer workflow

All work explicitly assigned to the SAHAB maintainer's AI development workflow is performed directly on the current `main` branch:

- Fetch and inspect the latest `main` head before each change.
- Do not create feature, fix, phase or batch branches, and do not open pull requests or merge branches.
- Make focused, reviewable commits; prefer one file per commit and keep unrelated work separate.
- Never force-push, reset or rewrite shared `main` history.
- Tests, builds, lint, APK creation, GitHub Actions, deployment, installation and device checks require explicit user authorization. Do not trigger Actions or enable automatic builds.
- After every write, verify the resulting commit, current `main` head and exact changed files. If the head changes concurrently, stop and reconcile before retrying.
- External contributors who are not explicitly authorized to work in the upstream repository must not push or merge there. They should submit a focused issue, discussion, patch or reviewable fork/commit for maintainer consideration.

A useful bug report or patch should include:

~~~text
Title:
SAHAB version / commit:
Device and Android version:
Affected file(s) / class(es):
Steps to reproduce:
Expected result:
Actual result:
Root-cause evidence:
Proposed minimal fix:
Tests added or run:
Test environment and exact result:
AI tools used (if any):
Known limitations / unverified points:
~~~

## Builds, workflows, and releases

- Do not add or enable automatic builds, GitHub Actions execution, deployment, or release automation without explicit maintainer approval.
- Do not publish APKs or claim a release is ready without the maintainer's approval.
- Do not claim tests, builds, or device checks passed unless you personally ran them and can provide the output.
- The maintainer controls integration, build, device validation, versioning, and releases.

## Communication

Be respectful, specific, and evidence-driven. Explain disagreements technically. A small, reproducible bug report is more valuable than a large unverified rewrite.

If you are interested in helping, open an issue titled **"Contributor introduction — [your area]"** and briefly describe your Android/Kotlin experience, testing devices, areas of interest, and whether you use ChatGPT, Claude, or other development tools.

---

## ملاحظة للمساهمين باللغة العربية

مرحباً بك في مشروع سحاب. نرحب بالمبرمجين الذين يستخدمون ChatGPT أو Claude للمساعدة في فهم الكود، اكتشاف الأخطاء، كتابة الاختبارات، واقتراح التحسينات.

**آلية تطوير المراحل:** جميع تعديلات SAHAB المفوضة لسير عمل المالك تُنفّذ مباشرة على الفرع main فقط. لا تُنشأ فروع تطوير أو إصلاح أو مراحل، ولا تُفتح Pull Requests ولا تُجرى عمليات دمج فروع. افحص أحدث main قبل كل تعديل، واجعل كل commit محدوداً وقابلاً للمراجعة، وفضّل ملفاً واحداً لكل commit. لا تعِد كتابة سجل main أو تستخدم force-push. الاختبارات والبناء وLint وAPK وGitHub Actions وفحوص الجهاز والتثبيت والنشر تتطلب إذناً صريحاً، ولا يجوز تشغيل Actions أو تفعيل بناء تلقائي. بعد كل كتابة تحقّق من commit وHEAD والملفات المعدّلة؛ وإذا تغير HEAD بالتزامن فتوقف وأعد الفحص قبل المحاولة. أما المساهمون الخارجيون غير المفوضين فلا يرفعون مباشرة إلى المستودع ولا يدمجون شيئاً؛ يقدمون اقتراحاتهم أو patches للمراجعة.

وقبل استخدام أي مهارة (Skill) متاحة أو مثبتة ومرتبطة بالمهمة:
- حدّد جميع المهارات ذات الصلة واقرأ ملف التعليمات الكامل `skill.md` لكل مهارة باستخدام `skills__read` قبل استخدام أدواتها أو بدء سير عملها.
- اقرأ الملفات المرجعية أو المتطلبات الإضافية التي تشير إليها تعليمات المهارة.
- لا تعتمد على اسم المهارة أو وصفها المختصر أو معرفة سابقة بدلاً من قراءة تعليماتها الحالية.
- إذا لم توجد مهارة مناسبة ومتاحة، تابع وفق قواعد المستودع دون اختلاق مهارة.

قبل أي اقتراح:
- اقرأ قواعد هندسة المستودع وخريطة التطوير.
- افحص التنفيذ الحالي قبل إنشاء ملفات أو خدمات جديدة.
- اذكر بوضوح ما كتبه الذكاء الاصطناعي وما راجعته واختبرته بنفسك.
- لا ترسل أسراراً أو بيانات مستخدمين أو سجلات غير منقحة.
- لا تدّع نجاح إصلاح أو اختبار لم تنفذه فعلياً.

**أنا أتولى دمج التعديلات ومراجعتها على main؛ ساعدني في اكتشاف الأخطاء وتحسين سحاب بأدلة واختبارات واضحة.**

## License and permissions

The repository being publicly visible does not, by itself, grant permission to reuse, redistribute, or relicense its code. Until the maintainer adds an explicit license, do not assume that the project is under an open-source license. Any contribution and its permitted use must be clarified with the maintainer.
