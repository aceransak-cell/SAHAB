## 0.22.0 (versionCode 26)

- Remove emoji characters from voice-entered text at the command parser, compound-task planner, and final Accessibility text-injection boundary. Ordinary Arabic/English text, punctuation, and Arabic diacritics are preserved; emoji-only input is rejected as empty.
- Fix Arabic text-range and drag parsing when speech recognition produces either «إلى» or «الى» (both normalize to supported forms).
- Fix ordinal selection parsing after Arabic normalization, including «النتيجة الثانية» and related feminine ordinal forms; accept both «نتيجة» and its normalized form «نتيجه».
- Preserve the user's original text for typing instead of typing the normalized command string; this prevents loss of diacritics and punctuation.
- Replace the previous emoji-preservation regression test with tests that require emoji removal and exact preservation of ordinary text.
- Add regression coverage for both common spellings of «إلى» in range selection and drag commands.
- Bump app version to 0.22.0 (versionCode 26).
- No Gradle build, tests, or GitHub Actions were run. The user must build and report the first test/build output; earlier Build 7 also reported a separate SkillLearningPolicy reliability test failure that has not yet been rechecked against this source revision.

## 0.21.0 (versionCode 25)

- Make voice copy distinguish clipboard copying («انسخ النص») from importing a question image («اختر صورة» / «انسخ نص الصورة»), preserving both workflows with unambiguous phrases.
- Verify copy by checking the actual clipboard content when Android exposes it; selected text from visible non-editable nodes is copied directly. A successful Accessibility action alone is no longer treated as proof.
- Verify paste by checking that the focused field changed; use a guarded text-replacement fallback only when selection offsets are available. This also avoids requiring background clipboard reads on Android versions that restrict them.
- Verify typed text after ACTION_SET_TEXT, including Arabic/English mixed text; preserve the exact ordinary Unicode string and report failure if the target field does not contain the requested text.
- Limit recognizer-chime suppression to short windows around recognition start/end instead of muting system and notification streams for the entire listening session. User audio levels are restored automatically; Android/OEM providers may still play chimes because SpeechRecognizer exposes no supported per-session mute API.
- Keep camera and installed-app catalog functions internal; no visible camera or installed-apps buttons are added to the main interface.
- TTS continues to use Android's installed text-to-speech engine and language data. If Arabic voice data is missing, SAHAB reports the exact setup requirement rather than silently speaking Arabic with an unrelated voice.
- Add parser regression tests for clipboard-copy versus image-import phrases.
- No Gradle build, tests, or GitHub Actions were run. Device verification is required, especially copy/paste and chime behavior on OnePlus 13 / Android 16.

## 0.20.0 (versionCode 24)

- Remove the visible camera and installed-apps buttons from the main screen while retaining the camera/OCR and app-catalog functions for internal and voice-command flows.
- Copy successful local OCR output to the device clipboard before continuing the existing ChatGPT handoff; no OCR image or text is uploaded to a SAHAB server.
- Extend voice copy to attempt copying selected text from visible, non-editable accessibility nodes as well as focused editable fields.
- Start the first-run special-access flow after microphone permission: guide the user to grant modify-system-settings access for brightness and enable SAHAB Accessibility for screen reading/control. Android still requires the user to confirm these protected settings manually; the camera app handles its own camera permission.
- Tighten TTS language selection so Arabic text is not silently spoken using an unrelated default voice when Arabic voice data is missing.
- Mute system and notification audio streams while the listening service is active to suppress common recognizer start/end chimes, then restore their previous levels on shutdown. Android/OEM speech providers may still emit sounds on other audio streams; this cannot be guaranteed away through the public SpeechRecognizer API.

## 0.19.0 (versionCode 23)

- Restore the proven version 5 speech-recognition path by using Android's configured speech provider by default instead of forcing the dedicated on-device recognizer whenever one is advertised.
- Explicitly request Arabic recognition with `EXTRA_LANGUAGE = "ar"`, as version 5 did; keep partial results and the persistent foreground listening service.
- Keep a strict local-only option: it uses the dedicated on-device recognizer only when Android reports it available. The normal provider is asked to prefer offline recognition and may use its configured fallback when permitted.
- Remove automatic multi-language switching from the live command-recognition request for now; it was not part of the known-working version 5 path and could select unsupported language models. Multilingual OCR and TTS are unchanged.
