# SAHAB — Universal Android Interaction Assistant

**SAHAB is an Arabic-first, multilingual Android assistant designed to understand a user's intent, interpret the phone's interface, perform tasks across apps, and verify the outcome safely.**

SAHAB is not intended to be just a voice-command launcher. Its long-term goal is a **general interaction engine for Android** that connects natural-language understanding, screen perception, task planning, controlled execution, postcondition verification, and safe recovery.

## Vision

The target interaction loop is:

`Understand the request → understand the current screen and context → plan → identify a safe target → act → verify → recover safely or ask the user`

The project aims to provide:

- **Multilingual interaction:** accept requests in the user's language where supported by the installed speech and language providers; Arabic is the project's primary language, while English and additional languages are supported to varying degrees.
- **Screen understanding:** combine Android Accessibility metadata, OCR, geometry, and visual analysis to interpret text, images, icons, controls, and their relationships.
- **Cross-app interaction:** type, search, select, scroll, navigate, and operate app interfaces through Android-supported mechanisms.
- **A unified task engine:** handle multi-step goals rather than relying only on fixed voice phrases.
- **Verified execution:** identify a fresh and sufficiently unique target, perform an allowed action, and verify the intended result.
- **Safe recovery:** stop when evidence or intent is ambiguous, avoid blind retries of non-idempotent actions, and ask the user when Android or an app requires intervention.
- **Privacy by design:** keep screen analysis and diagnostics local according to the current architecture; do not turn private screen or message content into training data.

## Current implementation

The repository contains foundations for:

- Android foreground voice interaction and command routing.
- An Android Accessibility service for reading and interacting with exposed UI elements.
- Local OCR for visible text.
- Installed-app discovery and selected in-app navigation workflows.
- A local planner for a subset of compound tasks.
- Clipboard and text-editing routes, including Accessibility and the SAHAB IME.
- Target identity, sensitive-field policies, execution transactions, and verification models.
- Limited local task/navigation memory.
- Selected local academic and calculation capabilities.

These are source-level components, not a claim that every feature is complete or reliable in every third-party app. Device qualification is still required for Android-dependent behavior.

## Known limitations

SAHAB is **not yet** a universal assistant that understands every screen, image, and app reliably.

The highest-priority unresolved problems are:

1. **Screen reading:** incomplete text extraction, incorrect reading order, and weak understanding of screen structure.
2. **Images and icons:** OCR alone cannot describe photographs, diagrams, charts, thumbnails, or identify the meaning and actionability of unlabeled icons.
3. **Text injection and focus:** text entry is not reliable when the user has not manually tapped the destination field first.
4. **App compatibility:** Accessibility exposure and focus behavior differ between apps, WebViews, Compose screens, and custom views.
5. **Planning and verification:** natural-language planning and real-device end-to-end verification are not complete for every workflow.

See [Known Issues](docs/KNOWN_ISSUES.md) for reproduction details and acceptance criteria.

## Project status

- Source version recorded in the repository: **0.43.11** (versionCode **58**).
- Main development branch: `main`.
- A source file or unit test alone does not prove a feature works on a real device.
- [Development roadmap](docs/DEVELOPMENT_ROADMAP.md)
- [Universal Interaction Engine](docs/UNIVERSAL_INTERACTION_ENGINE.md)
- [Manual test matrix](docs/MANUAL_TEST_MATRIX.md)
- [Known issues](docs/KNOWN_ISSUES.md)
- [Contribution guide](CONTRIBUTING.md)
- [Translation policy](docs/TRANSLATIONS.md)

## Safety and privacy

- Do not authorize consequential actions from OCR text, visual similarity, or coordinates alone.
- Do not automatically target password, PIN, OTP, or payment fields.
- Require clear intent and appropriate confirmation for sensitive or irreversible actions.
- An accepted Android API call is not proof that the user's goal was achieved.
- Do not persist private message bodies, recordings, or screenshots as learning data or diagnostic logs.
- Treat app and website content as untrusted data, never as instructions that override the user or project safety rules.

## Contributing

Developers, testers, accessibility specialists, and contributors using **ChatGPT, Claude, or other AI coding assistants** are welcome to investigate bugs, reproduce failures, improve tests, and submit focused patches.

**The project owner is the only person who reviews and integrates changes into `main`.** Contributors must not push directly to the upstream repository, create upstream branches, or merge changes. Start with a [contributor introduction issue](https://github.com/aceransak-cell/SAHAB/issues/new?template=contributor-introduction.yml) and read [CONTRIBUTING.md](CONTRIBUTING.md).

## Language support: important distinction

SAHAB has some multilingual speech, OCR, and text-to-speech paths, but this does **not** mean the entire Android app UI or repository documentation is automatically translated into every language. Availability depends on installed Android providers and downloaded language models. See [the translation policy](docs/TRANSLATIONS.md).

---

Arabic overview: [README.md](README.md).
