# llama.cpp source snapshot

- Source: https://github.com/ggml-org/llama.cpp
- License: MIT; upstream LICENSE preserved unchanged. Preserve all bundled third-party notices and licenses when reusing vendored components.
- Purpose: C/C++ inference runtime for large language and multimodal models, built on ggml, with CLI, server, Android build guidance, hardware backends, and model-format tooling.
- Integration note: imported as a reference/native-runtime source snapshot only. Android adaptation requires a deliberate JNI/NDK build, ABI/backend selection, memory budgeting, and model compatibility work; this import does not integrate or build it. No SAHAB application code was changed and no build/tests were run.
- Source branch: master
- Source commit: 9965d267ddb48a24f3031691528c0a02b622bd99
- Destination: third_party/llama.cpp/
- Source tracked files: 5416
- Imported tracked files: 5416
- Source blob bytes: 227727296
- Blob SHA comparison: exact match
