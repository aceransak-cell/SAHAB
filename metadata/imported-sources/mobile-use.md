# MobileUse source snapshot

- Source: https://github.com/MadeAgents/mobile-use
- Imported source commit: `f3e6cd29cb4d7a77369ecc689e294d687810fe92`
- Import destination: `third_party/mobile-use/`
- Import mode: complete flattened source snapshot; nested Git repositories are materialized as ordinary files.
- Git LFS: fetched and checked where tracked; residual LFS pointers are rejected.
- Original root `.gitmodules` is retained as provenance; its submodule directories are ordinary vendored directories in SAHAB.

## Pinned nested repositories

| Path | Repository | Commit |
|---|---|---|
| `third_party/android_env` | https://github.com/google-deepmind/android_env | `c16c209fb09b4082b0d28b2f84de8b1693a870cb` |
| `third_party/android_lab` | https://github.com/MadeAgents/Android-Lab | `373fc1d86617a5958a0ad768b1fc388e8722ba91` |
| `third_party/android_world` | https://github.com/MadeAgents/android_world | `9a207d1a378bacbef0dbf3b81b79c63369e11f7e` |

The original LICENSE files are preserved at the root and within each nested source directory.
