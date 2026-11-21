# SAHAB device-derived app navigation catalog

## Source

Generated from the attached `android-all-app-domains.txt` export produced from Android package-manager diagnostics on the user's device.

- 145 package sections were present in the source export.
- 64,480 lines and 3,541,178 bytes were analyzed.
- The export contains 8,203 `Scheme` lines, 6,869 `Authority` lines, and 38,167 `Path` lines.
- The runtime hint catalog includes 116 packages that declare at least one non-standard URI scheme or DNS-shaped authority.
- Those 116 records contain 494 non-standard scheme declarations and 1,110 DNS-shaped authority declarations.

## Runtime behavior

`AppNavigationCatalog` stores compact package-level scheme and host hints. When SAHAB opens a URL, it:

1. Finds catalog packages matching the URL's exact custom scheme or exact host.
2. Checks which matching packages are currently discoverable as installed launcher apps.
3. If exactly one package remains, asks Android to open the exact URI with an explicit package-scoped `ACTION_VIEW` intent.
4. If the package-scoped intent is rejected, or the match is ambiguous, falls back to Android's normal `ACTION_VIEW` resolution.

The normal launcher catalog remains dynamic through Android `LauncherApps`; the dump is not treated as a complete or permanent inventory of installed apps. No browser is substituted when an app launch command cannot find its target.

## Important evidence boundary

The source export aggregates schemes, authorities, and paths at package level. It does not retain intent-filter boundaries that prove which scheme, authority, and path belong together. Therefore the runtime catalog does **not** combine path patterns into guessed routes. Android's actual intent-filter matcher is the final authority: a package-scoped URI launch succeeds only if that installed app accepts the exact URI.

The export also includes non-navigation schemes such as file/content and many internal authorities. These are intentionally excluded from runtime deep-link hints. The runtime catalog keeps non-standard schemes and DNS-shaped authorities only; ordinary HTTP/HTTPS scheme declarations are not useful as package identifiers by themselves.

## Refresh

Re-run the package-manager export on the target device, analyze the new package sections, and regenerate `AppNavigationCatalog.kt`. Do not manually infer a package-to-path association from the aggregate output.
## Explicit music-provider routing

Voice requests that name a provider are routed to that provider rather than silently falling back to another player:

- YouTube: `com.google.android.youtube` with the public `https://www.youtube.com/results?search_query=...` search URL.
- YouTube Music: `com.google.android.apps.youtube.music` with `https://music.youtube.com/search?q=...`.
- Spotify: `com.spotify.music` with the `spotify:search:...` URI.
- Requests without a provider may try the configured YouTube Music and Spotify search candidates.

These are **search hand-offs**, not direct track-play APIs. Opening a search page is not evidence that a song started. SAHAB must not report playback success until a later implementation can identify an unambiguous matching result, activate it, and verify the active player state. The current implementation leaves result selection to the user.

App package names and URI schemes from the command catalog are hints only. A route must still be tested on the target device and accepted by Android; an app's launcher component does not prove that a custom URI is supported.
