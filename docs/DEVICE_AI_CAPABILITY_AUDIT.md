# Device AI Capability Audit — OnePlus 13 / Android 16

**Date:** 2026-11-24  
**Repository branch:** `main`  
**Device evidence source:** user-provided Termux/ADB output  
**Purpose:** record verified platform capabilities and define a safe integration boundary for SAHAB.

## 1. Device and platform evidence

The inspected device reports Qualcomm SoC model `SM8750`, Android 16 / SDK 36, and the following package features:

- `com.google.android.feature.AICORE_QC`
- `com.google.android.feature.AICORE_QC_SM8750`
- `com.oplus.android.feature.PAI`

Installed components observed:

- `com.oplus.aiunit` at `/product/priv-app/AIUnit/AIUnit.apk`
- `com.google.android.aicore`, version name `26.10.15.11.release.qc.prod_aicore_20261015.00_RC11`
- An OEM AICore stub package/version was also reported as `0.stub.oem.aicore_stub_for_android_B_RC02.728786427`.

These facts establish that the firmware advertises Qualcomm AICore support and contains OPLUS AIUnit/AICore packages. They do **not** establish that a third-party app can invoke a model, that a model is downloaded/ready, or that a public NPU inference runtime is installed.

## 2. OPLUS AIUnit findings

Package inspection exposed:

- `com.oplus.aiunit/.core.AIUnitService`, action `oplus.intent.action.AIUNIT_SERVICE`.
- `com.oplus.aiunit/.download.service.AIUnitDownloadService`, action `com.oplus.aiunit.BIND_DOWNLOAD_SERVICE`, protected by `com.oplus.permission.safe.AUTHENTICATE`.
- AIUnit requests vendor permissions including `com.oplus.permission.safe.AI_APP`, `com.oplus.permission.ai.AI_PATH_READ_WRITE`, and `com.oplus.permission.safe.AUTHENTICATE`.
- AIUnit lists optional native libraries `libaiboost.so`, `libaiboost_llm.so`, and `libaiboost_lvm.so`.

The service resolver table lists the AIUnitService action, but `cmd package query-services --brief -a oplus.intent.action.AIUNIT_SERVICE` returned `No services found`. This discrepancy is unresolved. The output does not include a definitive exported flag or a documented client protocol. The optional-library declarations are not proof that these libraries are installed, loadable by SAHAB, or a supported SDK.

The ServiceManager listing did not show a clearly named AIUnit Binder service. This is not conclusive for an Android bound service: package services and Binder services registered with ServiceManager are different mechanisms.

## 3. Google AICore findings

The package resolver table lists:

- `AiCoreNonIsolatedInferenceService`, protected by `android.permission.BIND_ON_DEVICE_SANDBOXED_INFERENCE_SERVICE`.
- `AiCoreGatewayService`, protected by `android.permission.BIND_ON_DEVICE_INTELLIGENCE_SERVICE`.

These are system binding permissions. SAHAB must not attempt to acquire them through privileged-permission workarounds, hidden APIs, reflection, shell grants, or manifest declarations. Their presence is not proof that a third-party application is an authorized client or that a usable model is available.

## 4. Qualcomm runtime / NPU evidence

A filename search under `/vendor`, `/odm`, `/system`, and `/product` for `*qnn*`, `*htp*`, `*hexagon*`, and `*snpe*` returned no paths in the supplied output.

Earlier inspection found Qualcomm DSP RPC/FastCV-related libraries such as `libadsprpc.so`, `libcdsprpc.so`, `libfastcvdsp_stub.so`, and `libfastcvopt.so`. These do not prove the presence of QNN/HTP inference runtime. A bounded filename search cannot prove that no compatible runtime exists elsewhere or under a different name.

**Current conclusion:** QNN/HTP/SNPE availability to ordinary SAHAB app code is **not established**.

## 5. What SAHAB may safely use now

1. Keep the existing Accessibility, OCR, speech, and task-verification paths as the working baseline.
2. Treat the device AI packages as optional capability candidates, not required dependencies.
3. Keep platform capability discovery separate from execution. Record only package/feature/service metadata and coarse availability states; never record screen text, transcripts, audio, message bodies, screenshots, or model prompts.
4. Do not bind to AIUnit until the service's exported state, required permission, supported transaction/API contract, and vendor compatibility are established from authoritative evidence.
5. Do not bind directly to AICore's protected services. Prefer a documented public Android API, if one is supported by the exact firmware and app target.
6. Do not add OPLUS signature permissions to SAHAB expecting them to be granted. Do not copy OEM libraries into the APK or load undocumented native libraries.
7. Design any future model integration behind an optional provider interface with runtime capability checks and a deterministic fallback. Provider absence/failure must not disable SAHAB commands or interaction.

## 6. Next validation gate

Before any runtime adapter is implemented, obtain all of the following:

- Definitive `AIUnitService` exported state and its service-level permission from the installed APK manifest/package metadata.
- A documented or reverse-engineering-authorized, non-invasive description of the service's client contract and supported model/task identifiers.
- Confirmation that the required OEM libraries are actually present for arm64 and compatible with the app process; declarations in `usesOptionalNativeLibraries` are insufficient.
- A public, supported API and permission model that a normal third-party app can use, or explicit confirmation that the integration requires an OEM-signed/system app (in which case SAHAB must not attempt it).
- A runtime smoke test on the target device, with a harmless non-user-data test input and clear success/failure evidence.

If these gates cannot be satisfied, leave the OPLUS/AICore adapter disabled and proceed with an independently supported local inference runtime or cloud/Drive-managed model distribution, without claiming NPU acceleration.

## 7. Verification status

- ADB outputs were inspected as user-provided evidence.
- No service was bound or invoked.
- No protected permission was granted or bypassed.
- No OEM native library was loaded.
- No runtime inference test was performed.
- No APK build, unit test, lint, installation, or device-side SAHAB test was performed for this audit.

**Status:** evidence recorded; integration candidate only; not implemented and not device-verified.
