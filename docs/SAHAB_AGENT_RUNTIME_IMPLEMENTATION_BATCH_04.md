# SAHAB Content Asset Registry — Batch 04

## Scope

This batch adds a native Android metadata registry for licensed content assets and connects the Wikimedia Commons search workflow to storyboard scene numbers.

## Implementation

- `ContentAssetRegistry.kt` creates a bounded asset record from a Commons search result only after independently re-running the current `ImageLicensePolicy`.
- Each record stores a stable content-derived ID, scene number, title, HTTPS media URL, source page URL, creator, license identifier and URL, attribution requirement, rendered attribution text, and capture timestamp.
- The registry persists validated metadata in app-private SharedPreferences. Writes merge by stable ID and are bounded to 500 records and 1 MB of JSON. One save operation accepts at most 120 records.
- Loading revalidates every record and skips malformed or no-longer-accepted entries.
- `AgentDashboardActivity` now accepts a scene number, clears stale search candidates before a new search, and offers an explicit save action. The user can view the generated attribution lines and current saved-record count.
- `SahabAgentCatalog` now lists the persistent registry as part of the partial content-production capability.
- Unit tests cover scene linking, attribution retention, public-domain handling, rejected licenses, invalid URLs, and scene-ordered attribution output.

## Safety and scope boundaries

- No image bytes are downloaded or cached. Only metadata and source/media URLs are persisted.
- Search acceptance is not a legal guarantee. The source page and license terms must still be reviewed before publication; ShareAlike and other applicable obligations remain in force.
- The registry is local to the app and does not upload asset metadata.
- This batch does not generate a complete storyboard, select one definitive image per scene, synthesize audio, create captions, render video, or publish to YouTube.
- No new third-party dependency was added.

## Verification

- Source files and commit state were inspected on `main`.
- Tests were authored but not executed.
- No Gradle build, lint, GitHub Actions run, APK build, install, or device test was run.
- Runtime persistence and Android UI behavior therefore remain unverified.
