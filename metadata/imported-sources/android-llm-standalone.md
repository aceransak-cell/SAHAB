# Android LLM Standalone source snapshot

- Source: https://github.com/Antonius74/android-llm-standalone
- License declaration: upstream README permits use under MIT unless otherwise noted, but no standalone LICENSE file exists in the pinned tree. Confirm the license grant before redistribution.
- Purpose: small native Android proof of concept using Kotlin, Jetpack Compose, JNI/C++, and llama.cpp for fully local GGUF inference.
- Dependency note: CMake FetchContent references llama.cpp tag b3561; that dependency is not vendored in this repository snapshot. Review/pin its exact commit and preserve its MIT license when integrating.
- Model note: no model weights are bundled. Gemma weights are subject to Google Gemma Terms of Use; model licensing is separate from the app code.
- Integration note: imported as a reference implementation only. README describes CPU-first inference, a 2,048-token context, greedy sampling, and in-memory single-turn chat; assess those constraints before adopting the code in SAHAB. No SAHAB application code was changed and no Android build was run.
- Source branch: main
- Source commit: 52c69f6cdf1fc73447553bb74f6cc4ee17e813f2
- Destination: third_party/android-llm-standalone/
- Source tracked files: 25
- Imported tracked files: 25
- Blob SHA comparison: exact match
