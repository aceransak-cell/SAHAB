# SAHAB Agent Runtime — Implementation Batch 02

Date: 2026-12-30
Target branch: `main`

## Scope delivered

This batch advances the research and content-agent migration without adding a third-party runtime dependency.

### Wikimedia Commons image research

Added `CommonsImageSearchAgent.kt`:
- Uses the Wikimedia Commons API over HTTPS.
- Limits query length, requested result count, response bytes, connect time, and read time.
- Parses the Commons structured `extmetadata.*.value` fields.
- Returns only HTTPS image URLs and HTTPS source-page URLs.
- Applies `ImageLicensePolicy` before exposing an image as reusable.
- Preserves creator, license identifier, license URL, source page, and attribution decision.
- Excludes unknown/incomplete licenses and non-commercial/no-derivatives/restricted-rights entries from the accepted result list.

### License normalization correction

Updated `ImageLicensePolicy` to normalize spaces and underscores as separators. This fixes valid Commons labels such as `CC BY 4.0` and `CC BY-SA 4.0` being missed by the prior exact-string matcher.

### Dashboard integration

Added a licensed-image search section to `AgentDashboardActivity`. The user can enter a search phrase and review accepted image metadata, source URLs, and attribution requirements. Search runs on the existing worker executor.

### Tests authored

Expanded `ImageLicensePolicyTest` with:
- Commons license-label normalization.
- CC BY-SA acceptance with creator and HTTPS license URL.
- Parsing a representative Commons extmetadata payload.
- Verification that attribution-required images preserve creator metadata.

## Safety and scope boundaries

- This is image discovery and license metadata screening, not an image-recognition model.
- Passing the local license gate is not legal advice and does not replace checking the exact file page, jurisdiction, depicted-person/property rights, trademarks, or additional restrictions.
- CC BY-SA obligations are surfaced; downstream publication must preserve applicable ShareAlike terms.
- The API response is bounded; there is no automatic bulk download or automatic reuse/publishing.
- No external speech engine was added. Android system speech remains the project default.
- No Media3 dependency, video encoder, YouTube OAuth, or automatic publishing was added in this batch.

## Verification status

- Source files and commit heads were inspected on GitHub after writes.
- Unit tests were added/updated but were not executed.
- No Gradle build, lint, GitHub Actions, APK build, install, or device test was run.
- Runtime behavior against the live Commons API remains unverified in this batch.

## Next implementation targets

1. Connect the existing Gemini/DeepSeek research providers and RSS results into a source-grounded research brief with preserved citations.
2. Add a script-drafting stage that keeps source-backed claims distinct from narration suggestions.
3. Add a durable project asset manifest for image attribution and source provenance.
4. Implement the Android-system TTS rendering and caption timing adapter.
5. Evaluate Media3 composition against the app's minSdk/AGP/Kotlin setup before adding a pinned dependency.
