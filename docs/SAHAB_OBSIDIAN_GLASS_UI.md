# SAHAB Obsidian Glass UI

Date: 2026-11-27

## Visual direction

The primary SAHAB surfaces now use the Obsidian Glass identity:
- matte near-black canvas and graphite secondary layers;
- smoked-glass cards with translucent charcoal gradients;
- thin cool-chrome strokes and restrained silver/cyan highlights;
- Arabic-first RTL layout, consistent spacing and touch targets;
- quiet system bars and a low-importance foreground-service notification.

Android owns the final notification rendering. SAHAB can set notification tint, privacy visibility, channel importance and quiet channel defaults; it cannot force a genuinely transparent system notification background across OEM skins.

## Five redesigned interfaces

1. Main assistant cockpit — brand/status strip, hologram focus card, listening/transcript surfaces and grouped settings/tools/learning/diagnostics.
2. Intelligence settings — separate Gemini, DeepSeek and screen-vision consent surfaces; encrypted-key actions and active-provider status are retained.
3. Knowledge notebooks — private library and notebook detail pages use glass cards, consistent source rows and highlighted selection controls. Import, local PDF encryption/OCR, source selection, deletion and explicit cloud-send confirmation logic remain in the Activity.
4. Deep reader — secure HTTPS-only WebView configuration and article extraction lifecycle are retained; only the reader chrome and control panel are restyled.
5. Article brief — saved summary, extraction status, source URL and history navigation use a dark editorial hierarchy.

## Shared implementation

SahabGlassUi centralises palette tokens, backdrop rendering, smoked-glass surfaces, labels, chips, actions, fields, dividers, spacing and system-bar behavior. SahabInterfaceTheme applies the same graphite identity to the existing hologram variants without removing their individual accent colors.

## Verification boundary

This commit changes presentation code and theme resources only. No Gradle build, unit tests, APK packaging, installation or physical-device visual inspection was run. Android notification backgrounds and WebView page content remain partly controlled by the OS and the loaded website respectively.
