## 0.21.0 (versionCode 25)

- Make voice copy distinguish clipboard copying («انسخ النص») from importing a question image («اختر صورة» / «انسخ نص الصورة»), preserving both workflows with unambiguous phrases.
- Verify copy by checking the actual clipboard content when Android exposes it; selected text from visible non-editable nodes is copied directly. A successful Accessibility action alone is no longer treated as proof.
- Verify paste by checking that the focused field changed; use a guarded text-replacement fallback only when selection offsets are available. This also avoids requiring background clipboard reads on Android versions that restrict them.
- Verify typed text after ACTION_SET_TEXT, including Arabic/English mixed text and emoji sequences; preserve the exact Unicode string and report failure if the target field does not contain the requested text.
- Limit recognizer-chime suppression to short windows around recognition start/end instead of muting system and notification streams for the entire listening session. User audio levels are restored automatically; Android/OEM providers may still play chimes because SpeechRecognizer exposes no supported per-session mute API.
- Keep camera and installed-app catalog functions internal; no visible camera or installed-apps buttons are added to the main interface.
- TTS continues to use Android's installed text-to-speech engine and language data. If Arabic voice data is missing, SAHAB reports the exact setup requirement rather than silently speaking Arabic with an unrelated voice.
- Add parser regression tests for clipboard-copy versus image-import phrases and preservation of emoji in typed-text commands.
- No Gradle build, tests, or GitHub Actions were run. Device verification is required, especially copy/paste and chime behavior on OnePlus 13 / Android 16.

## 0.20.0 (versionCode 24)

- Remove the visible camera and installed-apps buttons from the main screen while retaining the camera/OCR and app-catalog functions for internal and voice-command flows.
- Copy successful local OCR output to the device clipboard before continuing the existing ChatGPT handoff; no OCR image or text is uploaded to a SAHAB server.
- Extend voice copy to attempt copying selected text from visible, non-editable accessibility nodes as well as focused editable fields.
- Start the first-run special-access flow after microphone permission: guide the user to grant modify-system-settings access for brightness and enable SAHAB Accessibility for screen reading/control. Android still requires the user to confirm these protected settings manually; the camera app handles its own camera permission.
- Tighten TTS language selection so Arabic text is not silently spoken using an unrelated default voice when Arabic voice data is missing.
- Mute system and notification audio streams while the listening service is active to suppress common recognizer start/end chimes, then restore their previous levels on shutdown. Android/OEM speech providers may still emit sounds on other audio streams; this cannot be guaranteed away through the public SpeechRecognizer API.
- No Gradle build, tests, or GitHub Actions were run; manual device verification is required.

## 0.19.0 (versionCode 23)

- Restore the proven version 5 speech-recognition path by using Android's configured speech provider by default instead of forcing the dedicated on-device recognizer whenever one is advertised.
- Explicitly request Arabic recognition with `EXTRA_LANGUAGE = "ar"`, as version 5 did; keep partial results and the persistent foreground listening service.
- Keep a strict local-only option: it uses the dedicated on-device recognizer only when Android reports it available. The normal provider is asked to prefer offline recognition and may use its configured fallback when permitted.
- Remove automatic multi-language switching from the live command-recognition request for now; it was not part of the known-working version 5 path and could select unsupported language models. Multilingual OCR and TTS are unchanged.
- Preserve later command execution, task planning, accessibility actions, and question-image features.
- No Gradle build, tests, or GitHub Actions were run; manual microphone and command verification is required.

## 0.18.0 (versionCode 22)

- Support both question-image paths: launch the camera from a voice command, or choose an existing photo/screenshot with «انسخ النص».
- Route both paths through the same local Arabic/English/Russian OCR pipeline; the selected image is copied to temporary app cache and deleted after processing.
- Automatically open ChatGPT, place the OCR text with the Russian step-by-step prompt into its message composer, and invoke Send through the enabled Accessibility service.
- Report limitations instead of claiming delivery when ChatGPT is unavailable, Accessibility is disabled, or the composer/Send control cannot be identified.
- Keep the original question-capture mode and its next-page command.
- No Gradle build, tests, or GitHub Actions were run; manual device verification is required.

## 0.17.0 (versionCode 21)

- Add voice aliases for question capture: "وضعية الغش" (joking alias only), "افتح الكاميرا", "انسخ الأسئلة", and "السؤال التالي".
- Keep question-capture mode active across page navigation until the user says "إنهاء وضع الأسئلة".
- After local OCR, open ChatGPT with extracted text and a concise Russian prompt asking for a direct answer and brief step-by-step explanation.
- The user must review and press Send in ChatGPT; SAHAB does not silently submit the message.
- No Gradle build, tests, or GitHub Actions were run; manual device verification is required.

## 0.16.0 (versionCode 20)

- Add automatic TTS language selection for Arabic, English, and Russian based on text script, with installed-voice fallback.
- Add a queryable availability list for Arabic, English, Russian, and Swedish TTS voices.
- Add camera capture through Android's installed camera app and on-device Tesseract OCR for Arabic, English, and Russian.
- Download OCR traineddata on first use and keep it in app-private storage for later offline recognition.
- Allow copying or explicitly sharing extracted text; do not upload images/text to a SAHAB server or auto-submit to ChatGPT.
- Camera permission remains managed by the external camera application; SAHAB does not directly open the camera hardware.
- On Android 14+, request automatic ASR language switching across Arabic, English, Russian, and Swedish when the system recognizer supports it; older Android versions keep provider defaults. Language model availability and provider support remain device-dependent.
- No Gradle build, tests, or GitHub Actions were run; manual device verification is required.

# Changelog

## 0.15.0 (versionCode 19)

- Add local battery percentage/charging-state and current-time responses through natural voice commands; no notification or persona buttons are added.
- Enforce silent output when the phone ringer is silent/vibrate or media volume is below 10; commands and system actions continue, while TTS feedback is suppressed.
- Select speech pitch/rate automatically from the request context: technical/academic explanations use a measured style, warnings use a restrained urgent style, explicit humor requests use a lighter style, and ordinary responses stay balanced.
- Add a local arithmetic evaluator with operator precedence, parentheses, Arabic-Indic digits, percentages, divide-by-zero rejection, and bounded exponent/result sizes.
- Add curated local chemistry and physics explanations, including the general saponification equation, speed of light, Newton's second law, kinetic energy, and density; add selected mathematics formulas.
- Refuse requests for dangerous chemical preparations, poisons, explosives, weapons, and related harmful materials; unsupported questions are not answered with invented equations.
- Add regression tests for parser routing, arithmetic, academic answers, and automatic voice styles.
- No Gradle build, tests, or GitHub Actions were run; device behavior remains to be checked manually.

# Changelog

## 0.14.0 (versionCode 18)

- Group Accessibility descendant text under its clickable result-row/card ancestor, so a title, subtitle, and preview can be read as one result item; keep ordinal selection aligned with the grouped label and reject ambiguous matches.
- Keep app-specific semantic ranking, now applied to grouped result candidates rather than isolated descendant labels.
- Expand Arabic task phrasing for current-app search, app search, and writing a question to ChatGPT.
- Make skill learning evidence-based: task success is recorded only when the relevant external effect is explicitly verified; search submission without readable results is not counted as verified success.
- Add task-generation guards so delayed callbacks from cancelled or superseded tasks cannot continue into a later task.
- Add regression tests for grouped result labels and new Arabic task paraphrases.
- Real-app result ordering, OEM behavior, and task execution remain unverified until manual device testing.
- No Gradle build, tests, or GitHub Actions were run.

# Changelog

## 0.13.2

- Improved app-aware candidate ranking by balancing result-specific vocabulary against common search, toolbar, navigation, and app-chrome signals.
- Added a regression test ensuring a search control does not outrank a YouTube video result solely because it contains search-related text.
- This is still candidate ranking over Accessibility-visible nodes, not full structural extraction of each app's result containers.
- No Gradle build, tests, or GitHub Actions were run.

# Changelog

## 0.13.1

- Fixed a safety edge case in ordinal result selection: when a fresh spoken result list supplies the target meaning, SAHAB no longer falls back to a different geometric ordering if the semantic label cannot be matched uniquely.
- Added pure matching tests for unique, ambiguous, and missing targets.
- This reduces the risk of opening a different item than the one the user selected.
- No Gradle build, tests, or GitHub Actions were run.

# Changelog

## 0.13.0

- Added demonstrative voice references («هذا»، «هذه»، «ذلك»، «تلك»).
- References resolve only to the last verified target on the same foreground package and unchanged screen fingerprint.
- Missing or stale context is rejected instead of guessing; the user is asked to name the element or reread results.
- Added parser and context-memory unit tests.
- No Gradle build, tests, or GitHub Actions were run.

# Changelog

## Unreleased — verified interaction follow-up

- Added screen-fingerprint verification callbacks for long-press, drag, and Home/Back/Recents navigation.
- The voice service now distinguishes accepted gestures from observed screen changes and does not automatically repeat an inconclusive action.
- This is an additional safety check, not proof that the intended semantic operation succeeded; a drag may alter content without changing the screen fingerprint.
- No build, tests, or GitHub Actions were run.

# Changelog

## 0.12.0

- Added package-aware ranking for visible clickable candidates in YouTube, Chrome, WhatsApp, Telegram, Gmail, Maps, and Instagram using app vocabulary and Accessibility metadata.
- Added bounded local skill outcome memory with generic task-type success/failure aggregates and smoothed confidence indicators.
- Adapted the bounded retry budget from each task type's prior local success/failure history.
- Task outcome memory excludes transcripts, queries, messages, screen text, screenshots, and contact details.
- Added unit tests for app-aware ranking and the learning confidence/reliability policy.
- This is an adaptive experience foundation, not a self-modifying AI model. Automatic source-code changes, autonomous installation, and unrestricted network learning are not enabled.
- Full result-container extraction, dialect evaluation, OCR geometry, broad semantic planning, and device verification remain incomplete.
- No Gradle build, tests, or GitHub Actions were run automatically.

## 0.11.0 (versionCode 13)
- إضافة قراءة العناصر التفاعلية الظاهرة بأمر «اقرأ النتائج»، بترتيب الشاشة من الأعلى للأسفل ومن اليسار لليمين، مع نطقها بصوت عربي عند توفره.
- إضافة ذاكرة نتائج مؤقتة داخل الذاكرة فقط؛ تربط «افتح النتيجة الثانية» بآخر قائمة نتائج مقروءة، وتُبطلها عند تغير التطبيق أو بصمة الشاشة.
- تحسين اختيار العناصر باستبعاد العناصر الصغيرة أو المخفية أو المعطلة، وترتيب المرشحين بحسب مواضعهم وأدوار عناصر الواجهة، ورفض الضغط عند وجود تسميات متطابقة ملتبسة.
- التحقق بعد الضغط على عنصر مسمى أو نتيجة مرتبة وبعد التمرير من حدوث تغير في بصمة الشاشة؛ لا يعيد سحاب الإجراء تلقائياً إذا تعذر التحقق.
- التحقق من ظهور التطبيق المطلوب في المقدمة قبل بدء البحث داخله.
- إخفاء مناطق كلمات المرور وحقول رموز التحقق الحساسة من لقطة الشاشة قبل تمريرها إلى OCR المحلي.
- إضافة اختبارات لترتيب المرشحين، وسياق النتائج المؤقت، وتطبيع أسماء التطبيقات العربية.
- إضافة مصفوفة اختبار يدوي تغطي Android 16 وOxygenOS والبحث والصوت وOCR والخصوصية.
- لم يتم تشغيل Gradle build أو الاختبارات أو GitHub Actions؛ البناء والاختبار اليدوي مطلوبان.

## 0.10.0 (versionCode 12)
- إضافة فهرس مرئي للتطبيقات المثبتة داخل واجهة سحاب، مع إظهار لاحقة الحزمة عند تكرار أسماء التطبيقات.
- تحسين مطابقة أسماء التطبيقات لمنع فتح تطبيق عشوائي عند وجود أكثر من نتيجة متشابهة؛ يطلب سحاب اختياراً واضحاً بدلاً من التخمين، ويحفظ اختيار المستخدم محلياً للأوامر اللاحقة.
- الاحتفاظ بأنشطة التشغيل المتعددة للتطبيق نفسه عند ظهورها في Android Launcher، لدعم بعض بيئات التطبيقات المستنسخة التي يكشفها النظام.
- إضافة ملفات تعريف محلية لأسماء أزرار البحث في YouTube وWhatsApp وTelegram وInstagram وGmail وChrome وMaps وFacebook وX وTikTok.
- إضافة تمرير بإيماءات محسوبة: ربع الشاشة، نصف الشاشة، أو سحبة كاملة، مع عدد تكرارات محدود.
- إضافة أوامر الضغط المطول على عنصر مسمى وإغلاق لوحة المفاتيح عند وجود حقل نشط.
- إضافة تحديد الكل والنسخ واللصق داخل حقول الكتابة النشطة بأوامر صريحة.
- إضافة إيماءة سحب بين عنصرين مرئيين تسميهما صوتياً.
- إضافة تحديد مقطع نصي داخل حقل الكتابة بين عبارتين تحددهما صوتياً.
- تحسين البحث داخل التطبيقات بمحاولة الحقول القابلة للتحرير مباشرة قبل البحث عن زر أيقونة منفصل، وإضافة ملفات تعريف لأسماء البحث الشائعة.
- تحسين OCR المحلي بتوحيد الأرقام العربية والفارسية إلى أرقام لاتينية لتسهيل قراءة الأعداد.
- إضافة حالة مهمة محلية ذات نقاط تقدم وإلغاء، مع سجل أحداث تقني لا يحتفظ بمحتوى المهمة.
- تحسين ترتيب عناصر الاختيار الصوتي باستبعاد العناصر الصغيرة أو المعطلة وغير المرئية.
- إضافة وضع «محلي فقط» للتعرف الصوتي، مع خيار منفصل للسماح بمزود التعرف الذي يتيحه النظام؛ لا يتصل سحاب بخادم خاص به.
- إضافة سجل تشخيص محلي محدود إلى 100 حدث، لا يخزن النص المنطوق أو محتوى الشاشة أو جهات الاتصال أو الرسائل أو الروابط، مع إمكانية عرضه ومسحه من الواجهة.
- إضافة اختبارات وحدات أولية لمحلل الأوامر: التمرير الجزئي، التنقل، اختيار النتائج، الإرسال الصريح، والاتصال.
- لم يتم تشغيل Gradle build أو الاختبارات أو GitHub Actions؛ البناء والاختبار اليدوي مطلوبان.

## 0.9.0 (versionCode 11)
- استبدال قائمة فتح التطبيقات الثابتة بمكتشف تطبيقات Android المثبتة باستخدام MAIN/LAUNCHER وPackageManager، مع قراءة الاسم الظاهر وفتح Activity الفعلية.
- إزالة التحويل التلقائي إلى المتصفح عند تعذر العثور على التطبيق؛ يفتح المتصفح فقط عند طلب موقع صراحةً.
- دعم أسماء عربية شائعة للتطبيقات مع مطابقة أسماء المشغلات المثبتة، وإظهار فشل واضح بدلاً من فتح موقع غير مطلوب.
- إضافة أوامر الرجوع والشاشة الرئيسية والتطبيقات الحديثة عبر Global Accessibility Actions.
- تحويل البحث الصوتي في YouTube إلى استخدام واجهة البحث داخل التطبيق المثبت، وإضافة مسار بحث عام للتطبيقات المسماة التي تعرض حقلاً قابلاً للتعرف.
- إضافة مرادفات تمرير أوسع، بما فيها «اسحب للأعلى» و«حرك الشاشة للأعلى».
- إضافة أوامر الشاشة الرئيسية والرجوع والتطبيقات الحديثة عبر Accessibility Global Actions.
- إضافة اختيار العناصر والنتائج الأولى إلى الرابعة صوتياً عند وجود عناصر تفاعلية واضحة.
- إضافة محاولة نقر بالإيماءة على حدود العنصر المرئي إذا لم يعلن التطبيق عن عنصر قابل للنقر.
- حفظ سياق بنية الشاشة محلياً (اسم الحزمة، نوع النافذة، وبصمة العناصر) دون تخزين نصوص الشاشة أو لقطاتها.
- دعم «ابحث هنا عن ...» للبحث داخل التطبيق الحالي باستخدام حقل البحث ولوحة المفاتيح.
- تفضيل محرك التعرف الصوتي المحلي المدمج في Android عند توفره، مع الرجوع إلى مزود النظام عند عدم توفره.
- الحفاظ على OCR العربي والاستماع المستمر والإملاء والتحكم الحالي دون تغيير سلوك الإرسال الصريح.
- لم يتم تشغيل Gradle build أو الاختبارات أو GitHub Actions؛ البناء اليدوي مطلوب من المستخدم.

## 0.8.0 (versionCode 10)
- تحسين دورة الاستماع المستمر: منع بدء جلسات تعرف متداخلة، وتوحيد جدولة إعادة المحاولة حتى لا تتراكم مؤقتات الاستماع.
- إضافة إعادة محاولة تدريجية حسب نوع الخطأ، مع إعادة تهيئة SpeechRecognizer عند أخطاء العميل أو تعطل الجلسة.
- إضافة مهلة حماية للجلسة إذا توقف محرك التعرف عن الاستجابة، ثم إعادة تشغيل الاستماع تلقائياً.
- استقبال النتائج الجزئية لتحديث حالة «أسمع...» بهدوء دون تنفيذها؛ لا ينفذ سحاب الأمر إلا بعد وصول النتيجة النهائية لتجنب تنفيذ كلام غير مكتمل.
- تجاهل النتائج النهائية المكررة للجلسة الواحدة لمنع تكرار تنفيذ الأمر.
- التحقق من توفر محرك التعرف الصوتي قبل بدء الجلسة، مع توضيح الحالة إذا لم يوجد محرك متاح.
- لم يتم تشغيل Gradle build أو الاختبارات أو GitHub Actions؛ البناء اليدوي مطلوب من المستخدم.

## 0.7.0 (versionCode 9)
- إضافة تنقل ذكي يبدأ بالتطبيق المثبت، ثم ينتقل إلى رابط الويب عند غياب التطبيق.
- دعم فتح التطبيقات والمواقع الشائعة، وفتح ChatGPT على الويب كخيار احتياطي إذا تعذر فتح التطبيق.
- إضافة البحث في YouTube عن الأغاني والمسلسلات والحلقات، وفتح صفحة النتائج بدلاً من تشغيل نتيجة غير مؤكدة.
- إضافة البحث العام عبر Google وفتح عناوين المواقع المباشرة، والبحث عن أسماء المواقع التي لا يملك سحاب لها عنواناً معروفاً.
- توسيع قائمة التطبيقات المدعومة لتشمل YouTube وChrome وWhatsApp وTelegram وInstagram وTikTok وSpotify وMaps وGmail وFacebook وX وNetflix وShahid وWikipedia وGoogle.
- إزالة تفضيل وضع التعرف دون اتصال الإجباري الذي قد يمنع بعض مزودي الصوت من التعرف على الكلام، مع تحسين رسائل الأخطاء وإعادة المحاولة وإعادة استخدام SpeechRecognizer بين دورات الاستماع بدلاً من إنشائه من جديد في كل مرة.
- كتم قناة أصوات النظام أثناء الاستماع واستعادة مستوى الصوت السابق عند إيقاف الخدمة؛ قد تتأثر نقرات النظام أيضاً خلال هذه الفترة.
- إضافة أوامر تشغيل/استئناف وإيقاف مؤقت وكتم/إلغاء كتم عبر أزرار Accessibility المتاحة.
- إضافة تحقق من ظهور التطبيق أو نافذة خارج سحاب بعد طلب الفتح؛ إذا لم يظهر التطبيق يجرب فتح الموقع في المتصفح، ولا يعلن نجاحاً مؤكداً عند تعذر التحقق.
- لم يتم تشغيل Gradle build أو الاختبارات أو GitHub Actions؛ البناء اليدوي مطلوب من المستخدم.

## 0.6.0 (versionCode 8)
- إضافة SahabBrain كمخطط محلي لطلبات عربية مركبة واضحة، منها «اسأل شات عن ...» و«افتح شات واسأله عن ...».
- تنفيذ تسلسلي: فتح ChatGPT، انتظار الواجهة، تحديد حقل الرسالة القابل للتحرير بشكل محافظ، كتابة السؤال، ثم الإرسال لأن صيغة «اسأل» طلب إرسال صريح.
- دعم «اكتب ... وأرسل» كسلسلة كتابة ثم إرسال.
- إضافة التحقق من ظهور النص في شجرة Accessibility بعد الضغط على الإرسال؛ عند تعذر التحقق لا يعيد الإرسال تلقائياً ويطلب مراجعة المحادثة.
- إضافة إلغاء المهمة صوتياً بعبارات «ألغ المهمة» و«وقف المهمة».
- يقتصر الإدخال التلقائي في هذه الدفعة على خانة ChatGPT التي تحمل وصفاً/معرّفاً واضحاً للمراسلة؛ لا يكتب في حقل وحيد غير معروف لتجنب الكتابة في شاشة تسجيل الدخول.
- يعيد محاولة العثور على خانة الرسالة عند بطء تحميل ChatGPT، ويعيد البحث عن زر الإرسال فقط إذا لم يُنفذ الضغط.
- إذا لم يستطع سحاب تحديد حقل الرسالة بوضوح، يتوقف قبل الإرسال.
- لا توجد خدمة سحابية أو API ذكاء اصطناعي أو رفع للشاشة/النصوص؛ التخطيط الحالي محلي ومحدود بصيغ نوايا معروفة.
- لم يتم تشغيل Gradle build أو اختبارات أو GitHub Actions؛ البناء اليدوي مطلوب من المستخدم.

# سجل تغييرات SAHAB

## 0.5.0 (versionCode 7)
- إضافة وضع إملاء مستمر اختياري يبدأ بأمر «ابدأ الإملاء» بعد تحديد حقل كتابة نشط.
- أثناء وضع الإملاء، تُضاف المقاطع الصوتية المتعاقبة إلى النص الموجود بدلاً من استبداله، دون الحاجة إلى قول «اكتب» في كل مرة.
- إنهاء الوضع بأمر «إنهاء الإملاء»، أو تلقائياً إذا لم يعد هناك حقل كتابة نشط؛ وإيقاف الاستماع ينهي وضع الإملاء أيضاً.
- تظل أوامر سحاب المعروفة ذات الأولوية أثناء الإملاء، ولا يؤدي الكلام العادي إلى إرسال الرسائل أو الاتصال أو التمرير إلا إذا طابق أمراً معروفاً صريحاً.
- توسيع بعض صيغ الأوامر العربية للتمرير والإملاء وتوحيدها قبل التحليل.
- الإملاء محلي عبر خدمة التعرف على الكلام في الجهاز، ولا يضيف اتصالاً بخادم أو رفعاً لمحتوى الشاشة.
- لم يتم تشغيل Gradle build أو اختبارات؛ البناء اليدوي مطلوب من المستخدم.

## 0.4.0 (versionCode 6)
- إضافة محرك Tesseract4Android 4.9.0 للتعرف الضوئي على النصوص العربية.
- التقاط الشاشة عبر AccessibilityService فقط عند طلب «اقرأ الشاشة»، ثم دمج نص OCR مع النص المتاح في شجرة إمكانية الوصول.
- تنزيل ara.traineddata لأول مرة من مستودع tessdata_fast الرسمي وحفظه في مساحة التطبيق الخاصة، مع مهلات اتصال وحد أعلى لحجم التنزيل وملف مؤقت قبل الحفظ النهائي.
- معالجة الصورة محلياً على الجهاز؛ لا تُرفع لقطة الشاشة أو نتيجة OCR إلى خادم سحاب.
- يتطلب أول تنزيل للنموذج اتصال إنترنت. لا يضيف هذا الإصدار فهماً دلالياً كاملاً لوظائف الأزرار أو تخطيطاً ذاتياً للمهام؛ هذه مرحلة مستقلة لاحقة.
- لم يتم تشغيل Gradle build أو اختبارات؛ البناء اليدوي مطلوب من المستخدم.


## 0.3.0 (versionCode 5)
- نقل التعرف الصوتي إلى خدمة أمامية مستقلة بنوع microphone وإشعار دائم، لتستمر بعد مغادرة واجهة سحاب عندما يسمح Android بذلك.
- إضافة أذونات foreground service microphone وPOST_NOTIFICATIONS المطلوبة لإصدارات Android الحديثة.
- استمرار تنفيذ التمرير والإضاءة والضغط وقراءة عناصر الشاشة أثناء وجود سحاب في الخلفية، بالاعتماد على خدمة إمكانية الوصول.
- إضافة الإملاء الصوتي في حقل الكتابة النشط بأوامر مثل: اكتب مرحباً.
- إضافة إرسال صريح بأوامر مثل: أرسل أو أرسل الرسالة؛ لا يرسل سحاب تلقائياً.
- إضافة محاولة فتح ChatGPT من أمر صوتي عبر خدمة إمكانية الوصول، وتحتاج التحقق على الجهاز بسبب قيود تشغيل الواجهات من الخلفية.
- إضافة فتح شاشة الاتصال عبر ACTION_DIAL فقط، مع عدم إجراء المكالمة مباشرة.
- توسيع ذاكرة واجهات التطبيقات لحفظ تسميات العناصر التفاعلية ومعرّفاتها وفئاتها ومواقعها المرصودة، دون حفظ محتوى حقول كلمات المرور.
- استخدام معرّف العنصر المتعلم كخيار احتياطي فقط إذا تطابق عنصر حي واحد في الشاشة الحالية؛ لا يعتمد على إحداثيات قديمة للضغط.
- تنفيذ التمرير المتعدد بالتتابع مع مهلة بين الخطوات بدلاً من إرسال كل الحركات دفعة واحدة.
- تحسين قراءة شجرة الوصول إلى 200 عنصر نصي كحد أقصى.
- لم تتم إضافة OCR مستقل للنصوص داخل الصور بعد؛ النصوص التي لا تعرضها التطبيقات ضمن شجرة إمكانية الوصول قد لا تُقرأ.
- لم تتم إضافة تعلم آلي ذاتي لوظائف الأزرار؛ الذاكرة الحالية تحفظ أوصاف العناصر المرصودة وتساعد على التعرف عليها، لكنها لا تستنتج وظيفة زر غير واضحة.
- الاستماع المستمر ليس مضموناً إلى الأبد؛ قد يوقفه Android أو الشركة المصنّعة أو مزود التعرف الصوتي، خصوصاً عند تقييد الميكروفون أو قتل العملية.
- لا يوجد بناء تلقائي؛ البناء والاختبار يدويان.

## 0.2.0 (versionCode 4)
- توسيع قاموس الأوامر العربية للأرقام من 1 إلى 10، بما فيها الأرقام العربية الهندية والكلمات.
- دعم تمرير الشاشة للأعلى والأسفل من خطوة واحدة إلى عشر خطوات، مع مرادفات مثل اطلع، اصعد، ارفع، انزل، ونزل.
- دعم ضبط الإضاءة من 1% إلى 10%، وزيادتها أو خفضها تدريجياً بأوامر مثل ارفع شوي وقلل شوي.
- إضافة أمر قراءة عناصر الشاشة المتاحة: اقرأ الشاشة.
- إضافة الضغط على عنصر بالاسم: اضغط على إرسال، أو اسم أي عنصر ظاهر وقابل للنقر.
- توسيع خدمة إمكانية الوصول لقراءة النصوص وأوصاف العناصر وتذكر التسميات المرصودة لكل تطبيق محلياً.
- إبقاء فتح ChatGPT دون استدعاء إيقاف الاستماع صراحةً عند تشغيله.
- نقل خاصية شريط التنقل الفاتح إلى موارد API 27 لتفادي خطأ Lint السابق على minSdk 26.
- لم تتم إضافة OCR للصور أو كتابة الرسائل وإرسالها داخل ChatGPT في هذه الدفعة.
- الاستماع ما زال مرتبطاً بعمر MainActivity؛ التشغيل المستمر الموثوق في الخلفية يحتاج خدمة ميكروفون أمامية مستقلة واختبار قيود Android 16.
- لا يوجد بناء تلقائي؛ البناء والاختبار يدويان.

## 0.1.2 (versionCode 3)
- إضافة أسماء بديلة لفتح ChatGPT صوتياً: شات، الشات، جي بي تي، جيبتي، ويا سمسم.
- دعم صيغ أوامر مثل: افتح شات، افتح جي بي تي، افتح يا سمسم، شغل شات.
- تحسين تطبيع النص العربي بإزالة التشكيل والتطويل وتوحيد بعض الحروف.

## 0.1.1 (versionCode 2)
- إضافة البحث المحلي عن جهات الاتصال بالاسم بعد طلب إذن المستخدم.
- فتح تطبيق الاتصال باستخدام ACTION_DIAL مع تأكيد المستخدم قبل إجراء المكالمة.
- إضافة اختصار إلى معلومات التطبيق وإعدادات البطارية.
- عدم إبقاء الشاشة مضاءة قسراً أثناء الاستماع لتقليل استهلاك الطاقة.
- عدم طلب استثناء من تحسين البطارية أو تشغيل منظف ذاكرة.
