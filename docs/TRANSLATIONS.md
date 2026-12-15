# SAHAB Documentation Translation Policy

## Goal

Make SAHAB understandable to contributors worldwide while keeping technical meaning, safety requirements, and project ownership consistent.

## Languages

- **Arabic:** primary project language and maintainer communication language.
- **English:** international reference language for technical documentation, issues, architecture discussions, and contributor onboarding.
- **Other languages:** welcome through community translations. Initial priorities should be chosen from actual contributor demand rather than claiming unsupported coverage.

## What “automatic translation” means here

GitHub does not automatically translate every Markdown file in a repository into every language. SAHAB must not claim that it does.

Contributors may use ChatGPT, Claude, or another translation assistant to prepare translations. A human reviewer must check technical terms, code identifiers, links, warnings, and safety requirements before a translation is accepted.

No translation bot, external translation API, GitHub Actions workflow, or automatic publishing job is enabled by this policy. Such automation requires explicit approval from the project maintainer.

## Translation workflow

1. Keep the English technical reference and Arabic project overview aligned.
2. When a documentation change is made, update the corresponding translation in the same contribution when practical.
3. For additional languages, place translated documents under `docs/i18n/<language-code>/` (for example, `docs/i18n/de/` for German or `docs/i18n/es/` for Spanish).
4. Preserve headings, code blocks, file paths, API names, issue IDs, warnings, and links.
5. Never translate identifiers such as Kotlin class names, package names, commands, Git paths, or API symbols.
6. Mark machine-generated translations as drafts until reviewed by a fluent reader or a technically competent reviewer.
7. If a translation is behind the source, state the source revision or date it reflects.

## Translation quality checklist

- [ ] Meaning is faithful; no new feature or guarantee has been invented.
- [ ] Safety and privacy warnings remain complete.
- [ ] Code, commands, filenames, links, and identifiers remain exact.
- [ ] Known limitations are not softened or omitted.
- [ ] The translated document identifies its source language and revision.
- [ ] A reviewer has checked the result.

## Contributor help

If you can translate or review Arabic, English, German, Spanish, French, Russian, or another language, open a **Contributor introduction** issue and mention your language pair and technical background.

The project maintainer controls acceptance and integration of all translations into `main`.
