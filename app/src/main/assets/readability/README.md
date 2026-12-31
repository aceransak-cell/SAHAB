# Mozilla Readability

Vendored source: `Readability.js` from Mozilla's `@mozilla/readability` package, version **0.6.0**.

- Upstream: https://github.com/mozilla/readability
- Source file: https://github.com/mozilla/readability/blob/main/Readability.js
- Upstream source blob SHA at import: `5cff4540c63fa2dd1471804ac7c919bd988638ce`
- License: Apache License 2.0; see [LICENSE.md](LICENSE.md).
- Attribution: see [NOTICE](NOTICE).

SAHAB evaluates this parser only against a cloned WebView document and consumes its plain-text result. The extracted HTML is not rendered. The parser is bounded by SAHAB's `maxElemsToParse` setting and falls back to SAHAB's existing semantic extraction when it cannot produce a sufficiently complete article.
