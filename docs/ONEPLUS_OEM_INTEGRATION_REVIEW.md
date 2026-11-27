# OnePlus / OxygenOS Engineering Review for SAHAB

Reviewed: 2026-11-28

## Purpose

This review studies community-developed OxygenOS extensions and Android automation projects to identify portable engineering patterns for SAHAB. It does not authorize copying code, installing modules, requesting root, or depending on hidden OnePlus APIs.

## Primary references

### Oxygen Customizer

Source: https://github.com/DHD2280/Oxygen-Customizer  
Project overview: https://dhd2280.github.io/Oxygen-Customizer/

The project exposes many narrowly scoped features for OxygenOS: lock-screen presentation, Now Bar, notification behavior, quick settings, launcher layout, gestures, media behavior and backup/restore. Its setup requires a supported OxygenOS version, root through Magisk/KernelSU/APatch, and an LSPosed-compatible framework.

Portable lessons:
- Organize complex behavior as independent capabilities with separate enable/disable controls.
- Treat OS and module versions as explicit compatibility dimensions.
- Make backup/restore and recovery paths part of system customization UX.
- Distinguish an optional capability from a required core service.

Non-portable boundary:
- Its SystemUI/framework hooks require privileged execution. SAHAB is an ordinary Android assistant and must not add root, LSPosed, hidden API or SystemUI injection as a dependency.

### OnePlusPlusLauncher

Source: https://github.com/oenderg/OnePlusPlusLauncher

The project focuses on the OnePlus launcher app drawer. Its README explicitly targets launcher version 16.6.9 and Android 13+, with separate toggles for search autofocus, Enter-key launch, fuzzy title matching and search redirection. It aims to preserve OnePlus-native pinyin, aliases, DMP, multi-user and privacy-aware search behavior.

Portable lessons:
- Check the exact installed launcher version before enabling OEM-specific behavior.
- Add fuzzy matching as a fallback without discarding native exact matches or OEM aliases.
- Treat keyboard focus and Enter/Search actions as first-class interaction states.
- Keep optional behavior independently switchable.
- Fall back to standard Android behavior when the OEM package/version does not match.

Non-portable boundary:
- The implementation is an LSPosed module. SAHAB should not hook the launcher's private methods. The portable target is an in-app app-resolution/search experience backed by PackageManager and existing app aliases.

## Other source observations

- OS Updater (https://github.com/oxygen-updater/os-updater) separates release distribution channels and documents that the Play Store and GitHub builds come from the same source commit. This is a useful release-provenance pattern.
- build-props (https://github.com/oxygen-updater/build-props) stores device/region-specific property snapshots. Such data can classify a test environment, but a property value is not proof of API availability.
- OPLongshotXposed (https://github.com/Noisyfox/OPLongshotXposed) and OnePlusExtension (https://github.com/ttimasdf/OnePlusExtension) are legacy examples. They should not be treated as modern Android 16 compatibility references.
- OpenRing (https://github.com/SunZhi-Will/OpenRing) describes a no-root, on-device AccessibilityService RPA engine. It is a useful candidate for reviewing observe/act/verify sequencing and the boundary between the executor and the model.
- OpenDroid (https://github.com/JMAN730/opendroid) and Automatist (https://github.com/atj393/automatist-android) are additional Android-agent/automation candidates. Their README descriptions are discovery evidence, not proof of correctness on SAHAB's device.

## Mapping to SAHAB's current architecture

The current SAHAB AccessibilityService already has several foundations that align with the safer parts of these projects:

- Application-window selection explicitly excludes IME and accessibility-overlay windows.
- The service invalidates interaction generations on relevant accessibility events.
- Focused editor discovery requires a unique focused editable field in an application window.
- Interaction target snapshots retain package/window/identity/bounds/generation metadata without retaining field text.
- Global navigation has an asynchronous postcondition verifier and requires stable destination observations before reporting success.
- A compatibility synchronous scroll API is deprecated in favor of verified scrolling.

These are existing repository observations, not claims that all app interactions are fully verified. A per-action audit of text entry, click, long-press, send and multi-step task execution remains necessary.

## Proposed implementation sequence

1. **Read-only OEM fingerprint:** collect manufacturer, brand, model, API level, resolved HOME package and its installed version using public Android APIs. Do not persist sensitive app content.
2. **Capability registry:** represent only capabilities confirmed by installed package/version and public API availability. Unknown versions resolve to generic Android behavior.
3. **App search ranking:** exact package/activity and exact normalized label first; known aliases next; fuzzy title match last. Never replace a resolved launchable activity with a guessed package.
4. **Action contracts:** keep each click/type/scroll/navigation action bound to a fresh interaction generation and explicit postcondition. A successful dispatch alone remains unverified.
5. **User controls:** separate toggles for optional OCR fallback, diagnostic overlay, learned shortcuts and automation continuation. Default optional observation features off unless user enables them.
6. **Compatibility tests:** cover generic Android, OnePlus/OxygenOS, missing launcher package, changed launcher version, multi-user labels, RTL labels, stale windows, IME focus, overlay focus and app updates.

## Explicit non-goals

- No root, Magisk, KernelSU, APatch, LSPosed or Xposed requirement.
- No reflection into private OnePlus Launcher/SystemUI internals.
- No hard-coded assumption that every OnePlus device has the same launcher, package name, firmware or system resource.
- No automatic OTA/firmware download or installation.
- No claiming that README-listed features work on the user's OnePlus 13 without device validation.

## Status

Research and architecture mapping only. No Kotlin implementation, dependency, manifest permission, privileged service or device-side setting was changed in this review. The next code change should implement the read-only OEM fingerprint only after checking whether an equivalent abstraction already exists elsewhere in the current repository.


## Implementation checkpoint — 2026-11-28

### Implemented on main

- Added `OemDeviceProfile`, a read-only runtime fingerprint using public Android APIs:
  - manufacturer, brand, model, device and SDK level;
  - resolved default HOME component;
  - installed HOME package version name and version code when readable;
  - conservative OEM family classification for OnePlus, OPPO, realme and other devices.
- Added an explicit OnePlus integration status. Even when OnePlus and the HOME package/version are detected, status remains `GENERIC_PUBLIC_API_FALLBACK`. This is intentional: no private launcher hook or unsupported OEM behavior is enabled merely because the device is OnePlus.
- Exposed the profile through `AppCatalog.deviceProfile(context)` for diagnostics and later capability gating. No extra permission or package-visibility wildcard was added.
- Extracted installed-app ranking into `AppSearchRankingPolicy` and connected it to `AppCatalog.findMatches`.
- Added bounded Levenshtein typo tolerance for single-token app names of 4–32 characters. Fuzzy results score 70–77, below exact matches, prefix matches, token matches and substring matches. Multi-word fuzzy matching is deliberately disabled to avoid turning arbitrary spoken commands into app launches.
- Added JVM test sources for OEM family classification and app ranking. These tests have not been executed.

### Files changed

- `app/src/main/java/com/sahab/assistant/OemDeviceProfile.kt`
- `app/src/main/java/com/sahab/assistant/AppSearchRankingPolicy.kt`
- `app/src/main/java/com/sahab/assistant/AppCatalog.kt`
- `app/src/test/java/com/sahab/assistant/OemDeviceProfilePolicyTest.kt`
- `app/src/test/java/com/sahab/assistant/AppSearchRankingPolicyTest.kt`

### Safety and compatibility boundaries

- No root, Magisk, KernelSU, APatch, LSPosed, Xposed, reflection into private launcher code, or hidden API was introduced.
- No new Android permission or `QUERY_ALL_PACKAGES` declaration was introduced.
- The OEM fingerprint is read-only and does not transmit or persist device identifiers.
- A HOME component/version is diagnostic metadata only; it is not proof that a private launcher API exists.
- Generic Android LauncherApps/PackageManager resolution remains authoritative. The OEM fingerprint does not replace the current profile-aware app catalog.
- No Gradle build, unit tests, lint, GitHub Actions, APK install, or device validation was run in this pass.

### Additional OxygenOS 16 source-level comparison

Inspected the Kotlin implementation in [OnePlus Search Enhancer](https://github.com/zhangbaoshengrio/OnePlusSearchEnhancer), specifically `SearchResultHook.kt`, `EnterKeyLaunchHook.kt`, and `SearchHistoryManager.kt`. It targets OnePlus System Launcher 16.4.15 and uses LSPosed/YukiHookAPI to reach private launcher classes.

Portable behavior transferred into SAHAB:
- Exact title match, prefix match and substring match remain the highest deterministic ranking tiers.
- A bounded edit-distance fallback tolerates short ASR spelling errors.
- A lower-confidence ordered-subsequence fallback helps partial app-name input while staying below typo-distance matches.
- Search is performed over SAHAB's own PackageManager/LauncherApps inventory, not by replacing the OEM launcher result adapter.

Not transferred:
- Reflection hooks into private launcher classes, anonymous inner listeners, adapter item factories, or internal launch methods.
- OEM-specific Enter-key interception. SAHAB must use the focused app editor and public Android actions rather than hijacking launcher internals.
- Search-history persistence from the external module; SAHAB's existing app-focus memory remains the source until a retention policy is explicitly reviewed.