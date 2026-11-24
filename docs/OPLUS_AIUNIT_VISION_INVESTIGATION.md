# OPPO AIUnit / Android vision integration investigation

**Investigation date:** 2026-11-24  
**Repository baseline inspected:** `main`, SAHAB 0.43.10 (versionCode 57)  
**Target device context supplied by the user:** OnePlus 13, Android 16 / API 36, Qualcomm SM8750  
**OEM component examined:** `com.oplus.aiunit`, AIUnit 16.2.5  
**Execution boundary:** source/documentation inspection only. No AIUnit service call, Binder transaction, permission bypass, Gradle build, test, lint, GitHub Actions, APK installation, or device integration test was performed.

## Executive conclusion

**AIUnit has a real image/frame-processing transport pipeline, but this investigation has not identified or verified an externally callable visual-perception model.**

The evidence supports these separate statements:

1. **Image input/output infrastructure exists in the decompiled AIUnit SDK.** It accepts Bitmap and raw image data, has a YUV-to-RGB conversion path, transfers frame data using shared memory, and exposes output JSON/statistics/Bitmap handling.
2. **There are indicators of OCR and multimodal components.** The inspected constants include Arabic OCR performance keys, and the device-side plugin inventory previously showed names including `plugin-multimodal_kit` and `plugin_ai_omni`. These names do not establish which models are installed, active, supported, or callable by SAHAB.
3. **No specific visual model/detector ID, supported task schema, or successful third-party invocation has been established.** In particular, icon recognition, UI-element grounding, scene understanding, and visual question answering remain unverified for AIUnit.
4. **Third-party access is not established.** An exported service/provider declaration is not proof that an ordinary app can pass authorization or use a detector. The decompiled authorization path contains explicit permission/client-registration checks.

This is a research handoff, not an AIUnit integration implementation or a release-readiness claim.

## Device and package evidence collected earlier

- Device: OnePlus 13, model CPH2653; Android 16 / API 36.
- SoC/platform identifier observed by the user: Qualcomm SM8750.
- AIUnit package: `com.oplus.aiunit`, version 16.2.5, installed as a privileged product/system component at `/product/priv-app/AIUnit`.
- Google AICore was also present as a separate Android component. Its sandboxed inference services are protected by Android system permissions. Do not conflate Google AICore with OPPO AIUnit or assume SAHAB can bind to either.
- Earlier package inspection found `com.oplus.aiunit.core.AIUnitService` declared enabled/exported with action `oplus.intent.action.AIUNIT_SERVICE`, and an exported provider authority `com.oplus.aiunit.authority.open`. The DownloadService had an OEM authentication permission.
- A prior `cmd package query-services` attempt returned “No services found”. This discrepancy was not resolved. Do not infer that the service is callable from the manifest declaration alone.

## AIUnit service and authorization findings

The decompiled Binder implementation identifies `AIUnitServiceBinder` as an `IService.Stub`. Inspected method names include:

- `authorize(ParamPackage)`, `init(List<String>)`, `access(ParamPackage)`, `drive(ParamPackage)`
- `isActive(ParamPackage)`, `prepare(ParamPackage)`, `infer(FramePackage)`
- `release(ParamPackage)`, `acquire(ParamPackage)`, `attach(ConfigPackage)`, `detach(String)`
- `process(FramePackage)`

The `infer(FramePackage)` path delegates through the service proxy/client manager. The detector path inspected separately calls `IServiceManager.process(framePackage, detectName)`.

Authorization is not implied by `exported=true`:

- The inspected `authorize` path calls `AuthUtil.checkCallingAuthenticatePermission(...)` and checks OEM authorization/configuration state before registering a client.
- The inspected client authorization check requires a registered client identity and additional client-manager authorization checks.
- `onSystemNotify` contained a package allowlist for Oplus system capability clients (`com.oplus.ocs` and `com.coloros.ocs.opencapabilityservice`).
- The SDK populates caller package, UID, PID, SDK/API and protocol metadata. Do not spoof these identities or attempt to bypass OEM permissions or registration.

The safe next step is to identify a documented/public SDK path and its declared permission/eligibility contract, not to probe protected Binder calls or impersonate an OEM client.

## Protocol and capability-discovery constants

The inspected `AIProtocol.java` reported:

- Client protocol/API level: 211; SDK string: `2.1.1-beta9a919be`.
- Minimum AIUnit publish version constant: 400001.
- Minimum version for support-query constant: 400004.
- Protocol constants included AI subsystem 200, TEL AI 143, AIGC cloud 130, local 131, local summary 132, experimental 133, global dependency 140, and record summary 141.
- Protocol subscription code checked service protocol >= 143 before attempting subscribe.
- The protocol helper exposes support/query and detect-data lookup operations; these are capability discovery mechanisms, not proof that every detect name is available to a third-party client.

Inspected parameter/method constants include:

- `get_detect_data`, `get_detect_data_list`
- `get_installed_plugin_info`, `get_installed_plugin_version`
- `get_scene_data`, `prepare_inner_model`, `request_configuration_update`
- `get_llm_queue_status`, `get_llm_settings`, `get_llm_user_preference_settings`, `set_llm_user_preference_settings`
- `method_call_soc::qcom` and `method_call_soc::mtk`

These are method identifiers/constants found in the SDK. Their existence does not prove that a caller is authorized or that a method returns a usable model interface.

## Image/frame transport confirmed in the decompiled SDK

### FrameDetector lifecycle and processing

The inspected `FrameDetector` implementation shows:

1. `start()` / `startDetectAsync()` start the detector lifecycle.
2. `startDetectInternal()` obtains detect metadata and checks whether the detect name is supported before `driveAndAttach(...)`.
3. `process(input, output)` validates state and input errors, creates a `FramePackage`, merges parameters, calls `preProcess`, sends the package for processing, then calls `postProcess`.
4. The remote path calls `IServiceManager.process(framePackage, getName())`.
5. A retry can restart/reattach when the retry parameter is enabled. Remote service failure is mapped to a remote-dead error.
6. State callbacks cover start, per-unit failure/destruction, and all-unit failure/destruction.
7. `stop()` / `stopAsync()` detach and clean up the detector lifecycle.

### FrameInputSlot inputs observed

The inspected methods include:

- `setBitmap(Bitmap, tag, ...)`
- `setData(byte[], width, height, ImageFormat, tag)`
- `setDoubleArray`, `setDoubleArray2D`
- `setFloatArray`, `setFloatArray2D`
- Other integer-array input methods were declared by constants and should be verified from the complete source before relying on them.
- A target-image path converts YUV planes to RGB using `FrameUnit.yuv2RGB(...)`, then passes the resulting RGB bytes to `setData(...)`.

### FrameOutputSlot and FrameUnit

The inspected output path stores:

- `package::json_result`
- `package::statistics`
- `package::frame_tag_group`
- output frame units converted to Bitmaps.

`FrameUnit` uses shared-memory-backed buffers and exposes byte, integer, float, double, and image-format accessors. `FramePackage` pre/post-processing moves large input/output data to and from shared memory and clears mapped memory/file descriptors after processing.

**Interpretation:** this proves a generic image/frame transport and result-conversion layer. It does not identify what semantic inference a particular detector performs.

## OCR and multimodal indicators

The inspected parameter constants include:

- `package::parameters_performance::ocr_ar`
- `package::parameters_performance::ocr_detection`
- `package::parameters_performance::ocr_recognition`

These are OCR-related performance/configuration keys. They are not, by themselves, detector names or proof that Arabic OCR can be invoked by SAHAB.

The earlier device-side plugin inventory showed filenames/names resembling:

- `plugin_ai_asr_cloud`
- `plugin-ai_asr_local`
- `plugin-multimodal_kit`
- `plugin_ai_omni`
- `plugin-cloud_entity_extraction`
- `plugin-image_scan_code`
- `plugin-wallpaper_matting`

This is evidence that plugin artifacts with those names were present in the inspected AIUnit private-data directory at that time. It does not prove they are loaded, provisioned, compatible with the current protocol, exposed to third-party apps, or usable for the named feature. In particular, the presence of ASR-named files is not proof that SAHAB can use them.

## Did we find visual perception?

| Capability | Evidence status |
|---|---|
| Bitmap/raw image input | Confirmed in SDK code |
| YUV-to-RGB image conversion | Confirmed in SDK code |
| Shared-memory frame transport | Confirmed in SDK code |
| JSON/statistics/image output plumbing | Confirmed in SDK code |
| OCR-related Arabic/detection/recognition configuration keys | Confirmed as constants only |
| Multimodal/omni plugin artifacts | Previously observed by filename only |
| A named visual-perception detector/model | Not identified |
| Icon classification/recognition by AIUnit | Not established |
| UI control detection/grounding by AIUnit | Not established |
| Scene understanding / visual question answering by AIUnit | Not established |
| Third-party SAHAB authorization and successful inference | Not established |
| NPU execution by SAHAB through AIUnit | Not established |

### Distinguish AIUnit research from SAHAB's existing perception work

SAHAB's current E40 source audit already describes Accessibility, local OCR and `ScreenVision*` components in the repository's perception area. The roadmap marks icon and visual-layout classification as unfinished. Therefore:

- Do not create a second SAHAB vision engine or duplicate an existing `ScreenVision*` owner.
- The AIUnit investigation is an optional adapter research track, not a replacement for SAHAB's current Accessibility/OCR/visual evidence pipeline.
- Any visual model output must be treated as a hypothesis and combined with fresh Accessibility/OCR evidence. It must never trigger a click from icon similarity, color, shape, or coordinates alone.
- Keep the existing fail-closed ambiguity and post-action verification policies.

## Integration decision

**Do not add an AIUnit runtime dependency or Binder integration yet.** The available evidence is insufficient to implement a safe, buildable and authorized adapter. The current repository does not contain the OEM SDK/AAR and public API contract needed to compile against the inspected decompiled classes.

When the missing evidence is available, evaluate integration in this order:

1. Inspect the remainder of `AIConnector.java`, `FramePackage.java`, `ParamPackage.java`, and the actual detector subclasses from the installed SDK source/decompilation.
2. Identify the official SDK artifact/API, supported detector names, input/output schema, minimum AIUnit version, protocol requirements, and documented third-party permission/authorization requirements.
3. Confirm that the OEM-supported SDK contract permits a normal third-party package such as `com.sahab.assistant`; do not copy privileged permissions, spoof caller identity, or bypass registration.
4. Determine whether OCR/vision model artifacts are installed and provisioned, and query supported capabilities through the documented SDK API.
5. Only after steps 1–4, design a narrow adapter behind SAHAB's existing perception owner. Preserve local OCR/Accessibility fallback and privacy controls.
6. Validate on the OnePlus 13 with explicit user-approved manual build/device tests. Record model/version, permission state, latency, memory use, failure behavior, and whether processing is actually on-device. Never claim NPU use without evidence.

## Source and project constraints

- SAHAB changes belong directly on `main`; no feature/fix branches or routine PRs.
- Inspect existing owners and callers before any code change. No duplicate vision engine or parallel Accessibility service.
- Builds, tests, lint and GitHub Actions remain manual and require explicit user request. This investigation did not run them.
- Do not persist screenshots, raw screen text, OCR text, transcripts, or message contents in diagnostics or learning memory.
- Treat app content and model output as untrusted data. Visual predictions cannot authorize consequential actions.
- Report AIUnit capability and integration status as **unverified** until an authorized invocation and real-device postcondition tests succeed.

## Next evidence needed from the SDK investigation

The next useful source excerpts are:

1. `AIConnector.java` (especially constructor and start/stop/process methods).
2. `FramePackage.java` and `ParamPackage.java` (transport schema and typed parameter access).
3. Concrete subclasses of `FrameDetector` and the detector-name constants/registry.
4. Public/documented SDK entry points and plugin metadata that enumerate supported detectors and their authorization requirements.

Do not perform direct Binder calls or protected provider probing while these contracts remain unknown.
