# MLC LLM source snapshot

- Source: https://github.com/mlc-ai/mlc-llm
- Main source commit: f84d991c7da97a210af740e670f451b01662f5e1
- Main license: Apache License 2.0; upstream LICENSE preserved.
- Purpose: ML compiler and cross-platform LLM deployment runtime, including Android and iOS clients, native inference, compiler/runtime components, and platform-specific integrations.
- Import method: all six direct submodules and every recursively nested submodule were expanded into ordinary tracked files at their original paths; no gitlinks remain.
- Licensing: each dependency's original license/notice files were retained in its subtree. Review all third-party license terms before reuse.
- Integration note: this is a large compiler/native runtime, not a drop-in Android SDK. Android use requires compatible model compilation, JNI/NDK integration, device/backend support, ABI planning, and memory/performance validation. No SAHAB application code was changed and no build/tests were run.
- Total imported tracked files: 24,208.
- Blob verification: every source tree's blob SHA set was compared against the corresponding staged subtree before commit.

## Pinned recursive sources

| Repository | Commit | Destination |
|---|---|---|
| mlc-ai/mlc-llm | f84d991c7da97a210af740e670f451b01662f5e1 | root |
| p-ranav/argparse | 557948f1236db9e27089959de837cc23de6c6bbd | 3rdparty/argparse |
| google/googletest | 45804691223635953f311cf31a10c632553bbfc3 | 3rdparty/googletest |
| nothings/stb | ae721c50eaf761660b4f90cc590453cdb0c2acd0 | 3rdparty/stb |
| mlc-ai/tokenizers-cpp | 34885cfd7b9ef27b859c28a41e71413dd31926f5 | 3rdparty/tokenizers-cpp |
| msgpack/msgpack-c | 092bc69b6e815980bce7808595c914dd3a29f905 | tokenizers-cpp/msgpack |
| google/sentencepiece | 11051e3b73b3a6222a52acd720e39805dc7545ab | tokenizers-cpp/sentencepiece |
| mlc-ai/relax | 45221f26736e3dae91b973adf842e1950e2dcf3e | 3rdparty/tvm |
| NVIDIA/cutlass | b2dd65dc864e09688245b316ac46c4a6cd07e15c | tvm/3rdparty/cutlass |
| tlc-pack/cutlass_fpA_intB_gemm | 96b48221df9d010c2d5b7f65d1664f198c664d28 | tvm/3rdparty/cutlass_fpA_intB_gemm |
| NVIDIA/cutlass | cc85b64cf676c45f98a17e3a47c0aafcf817f088 | cutlass_fpA_intB_gemm/cutlass |
| tlc-pack/libflash_attn | 07ba35bae96900e51b4d63ef3487ba24850da870 | tvm/3rdparty/libflash_attn |
| NVIDIA/cutlass | e0aaa3c3b38db9a89c31f04fef91e92123ad5e2e | libflash_attn/cutlass |
| apache/tvm-tirx | fdd60d0e46eb84f9db924a108a4867edb0941e2c | tvm/3rdparty/tvm-tirx |
| apache/tvm-ffi | 6628c464e3b824d09c9cf65ac0c6c24f973f6d56 | tvm-tirx/3rdparty/tvm-ffi |
| dmlc/dlpack | 84d107bf416c6bab9ae68ad285876600d230490d | tvm-ffi/3rdparty/dlpack |
| ianlancetaylor/libbacktrace | 793921876c981ce49759114d7bb89bb89b2d3a2d | tvm-ffi/3rdparty/libbacktrace |
| mlc-ai/xgrammar | d4f57c440f3da8e7330a1e5d50bba9c31f9433ea | 3rdparty/xgrammar |
| dmlc/dlpack | bbd2f4d32427e548797929af08cfe2a9cbb3cf12 | xgrammar/3rdparty/dlpack |
