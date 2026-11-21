package com.sahab.assistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler

/**
 * Dispatches interpreted commands to focused domain controllers and Android actions.
 * Mutable service state is supplied through narrow callbacks.
 */
internal class VoiceCommandExecutor(
    private val context: Context,
    private val handler: Handler,
    private val taskState: TaskExecutionState,
    private val isDictationMode: () -> Boolean,
    private val setDictationMode: (Boolean) -> Unit,
    private val isActive: () -> Boolean,
    private val isRecognitionInProgress: () -> Boolean,
    private val setRecognitionResultHandled: (Boolean) -> Unit,
    private val incrementTaskGeneration: () -> Unit,
    private val saveStatus: (String) -> Unit,
    private val setBrightness: (Int) -> Unit,
    private val adjustBrightness: (Int) -> Unit,
    private val callContact: (String) -> Unit,
    private val launchMusicSearch: (SahabCommand.PlayMusic) -> Boolean,
    private val stopListening: () -> Unit,
    private val startRecognition: () -> Unit
) {

    fun execute(command: SahabCommand, spoken: String) {
        if (isDictationMode() &&
            command !is SahabCommand.StartDictation &&
            command !is SahabCommand.StopDictation &&
            command != SahabCommand.StopListening &&
            !SahabAccessibilityService.hasFocusedTextField()
        ) {
            setDictationMode(false)
            saveStatus("انتهى الإملاء لأن حقل الكتابة لم يعد نشطاً.")
        }
        when (command) {
            is SahabCommand.Scroll -> {
                saveStatus("أنفذ التمرير وأتحقق من تحرك الشاشة...")
                SahabAccessibilityService.scrollCurrentScreenVerified(
                    command.direction, command.steps, command.fraction
                ) { accepted, changed ->
                    SahabDiagnostics.record(context, "SCROLL", accepted && changed)
                    saveStatus(when {
                        !accepted -> "تعذر بدء التمرير. تحقق من خدمة إمكانية الوصول."
                        changed -> "تم التمرير وتغير محتوى الشاشة."
                        else -> "أرسلت إيماءة التمرير، لكن لم أتحقق من تغير الشاشة. لم أكررها تلقائياً."
                    })
                }
            }
            is SahabCommand.Brightness -> setBrightness(command.percent)
            is SahabCommand.BrightnessAdjust -> adjustBrightness(command.delta)
            SahabCommand.BrightnessUp -> adjustBrightness(1)
            SahabCommand.BrightnessDown -> adjustBrightness(-1)
            SahabCommand.TapReference -> {
                saveStatus("أتحقق من مرجعك إلى آخر عنصر على الشاشة الحالية...")
                SahabAccessibilityService.clickLastVerifiedTarget { accepted, changed ->
                    SahabDiagnostics.record(context, "REFERENCE_TAP", accepted && changed)
                    saveStatus(when {
                        !accepted -> "لم أجد مرجعاً واضحاً وصالحاً على الشاشة الحالية. قل اسم العنصر أو اقرأ النتائج مجدداً."
                        changed -> "نفذت الإجراء على العنصر الذي أشرت إليه وتغيرت الشاشة."
                        else -> "أرسلت الضغط على العنصر المشار إليه، لكن لم أتحقق من تغير الشاشة. لن أكرره تلقائياً."
                    })
                }
            }
            is SahabCommand.Tap -> {
                saveStatus("أبحث عن العنصر المطلوب وأتحقق من نتيجة الضغط...")
                SahabAccessibilityService.clickScreenElementVerified(command.target) { accepted, changed ->
                    SahabDiagnostics.record(context, "ELEMENT_TAP", accepted && changed)
                    saveStatus(when {
                        !accepted -> "لم أجد عنصراً واضحاً قابلاً للضغط."
                        changed -> "ضغطت على العنصر وتغيرت الشاشة."
                        else -> "أرسلت الضغط، لكن لم أتحقق من تغير الشاشة. لن أكرر الإجراء تلقائياً."
                    })
                }
            }
            is SahabCommand.TapOrdinal -> {
                saveStatus("أتحقق من العناصر المرئية قبل اختيار العنصر رقم ${command.index + 1}...")
                SahabAccessibilityService.clickScreenOrdinalVerified(command.index) { accepted, changed ->
                    SahabDiagnostics.record(context, "ORDINAL_TAP", accepted && changed)
                    saveStatus(when {
                        !accepted -> "لم أجد نتيجة مناسبة للترتيب المطلوب؛ لم أنفذ ضغطاً عشوائياً."
                        changed -> "تغيرت الشاشة بعد اختيار العنصر رقم ${command.index + 1}."
                        else -> "أرسلت الضغط على العنصر رقم ${command.index + 1}، لكن لم أستطع تأكيد تغير الشاشة. لن أكرر الضغط تلقائياً."
                    })
                }
            }
            is SahabCommand.LongPress -> {
                SahabAccessibilityService.longPressScreenElementVerified(command.target) { accepted, changed ->
                    SahabDiagnostics.record(context, "LONG_PRESS", accepted && changed)
                    saveStatus(when {
                        !accepted -> "لم أجد العنصر المطلوب للضغط المطول."
                        changed -> "نفذت الضغط المطول وتغيرت الشاشة."
                        else -> "أرسلت الضغط المطول، لكن لم أتحقق من تغير الشاشة. لن أكرره تلقائياً."
                    })
                }
            }
            is SahabCommand.Drag -> {
                SahabAccessibilityService.dragScreenElementsVerified(command.source, command.destination) { accepted, changed ->
                    SahabDiagnostics.record(context, "DRAG", accepted && changed)
                    saveStatus(when {
                        !accepted -> "لم أتعرف على موضعي العنصرين للسحب."
                        changed -> "نفذت السحب وتغيرت الشاشة."
                        else -> "أرسلت السحب، لكن لم أتحقق من تغير الشاشة. لن أكرره تلقائياً."
                    })
                }
            }
            SahabCommand.DismissKeyboard -> {
                val ok = SahabAccessibilityService.dismissKeyboard()
                SahabDiagnostics.record(context, "KEYBOARD_DISMISS", ok)
                saveStatus(if (ok) "أغلقت لوحة المفاتيح." else "لا يوجد حقل نشط يمكن إغلاق لوحة مفاتيحه.")
            }
            SahabCommand.CopySelection -> {
                val ok = SahabAccessibilityService.copyFocusedText()
                SahabDiagnostics.record(context, "COPY_TEXT", ok)
                saveStatus(if (ok) "نسخت النص المحدد إلى الحافظة." else "لم أجد تحديداً نصياً قابلاً للنسخ. حدد النص أولاً ثم قل: انسخ.")
            }
            SahabCommand.PasteIntoField -> {
                val ok = SahabAccessibilityService.pasteIntoFocusedField()
                SahabDiagnostics.record(context, "PASTE_TEXT", ok)
                saveStatus(if (ok) "لصقت محتوى الحافظة في الحقل النشط." else "افتح حقل كتابة نشطاً وحاول اللصق.")
            }
            SahabCommand.SelectAllText -> {
                val ok = SahabAccessibilityService.selectAllInFocusedField()
                SahabDiagnostics.record(context, "SELECT_ALL", ok)
                saveStatus(if (ok) "حددت النص داخل الحقل النشط." else "لم أجد نصاً في حقل كتابة نشط.")
            }
            is SahabCommand.SelectTextRange -> {
                val ok = SahabAccessibilityService.selectTextRange(command.startText, command.endText)
                SahabDiagnostics.record(context, "SELECT_TEXT_RANGE", ok)
                saveStatus(if (ok) "حددت المقطع المطلوب." else "لم أجد الكلمتين المحددتين داخل حقل الكتابة النشط.")
            }
            SahabCommand.DeletePreviousWord -> {
                val ok = SahabAccessibilityService.deletePreviousWord()
                SahabDiagnostics.record(context, "DELETE_PREVIOUS_WORD", ok)
                saveStatus(if (ok) "حذفت الكلمة السابقة من الحقل النشط." else "لم أتمكن من تحديد الكلمة السابقة في الحقل النشط.")
            }
            SahabCommand.DeleteSelection -> {
                val ok = SahabAccessibilityService.deleteSelection()
                SahabDiagnostics.record(context, "DELETE_SELECTION", ok)
                saveStatus(if (ok) "حذفت النص المحدد." else "لا يوجد تحديد نصي صالح للحذف.")
            }
            SahabCommand.DeleteAllText -> {
                val ok = SahabAccessibilityService.deleteAllText()
                SahabDiagnostics.record(context, "DELETE_ALL_TEXT", ok)
                saveStatus(if (ok) "أفرغت حقل الكتابة." else "لم أجد نصاً في حقل كتابة نشط.")
            }
            SahabCommand.InsertNewLine -> {
                val ok = SahabAccessibilityService.insertNewLine()
                SahabDiagnostics.record(context, "INSERT_NEW_LINE", ok)
                saveStatus(if (ok) "أضفت سطراً جديداً." else "الحقل الحالي لا يدعم إدراج سطر جديد أو لا يوجد حقل نشط.")
            }
            is SahabCommand.ReplaceText -> {
                val ok = SahabAccessibilityService.replaceText(command.oldText, command.newText)
                SahabDiagnostics.record(context, "REPLACE_TEXT", ok)
                saveStatus(if (ok) "استبدلت النص المطلوب بعد العثور على تطابق واحد." else "لم أجد تطابقاً واحداً واضحاً للنص المطلوب استبداله؛ لم أغيّر الحقل.")
            }
            SahabCommand.UndoTextEdit -> {
                val ok = SahabAccessibilityService.undoTextEdit()
                SahabDiagnostics.record(context, "UNDO_TEXT_EDIT", ok)
                saveStatus(if (ok) "تراجعت عن آخر تعديل نفذه سحاب." else "لا يوجد تعديل حديث يمكن التراجع عنه بأمان.")
            }
            is SahabCommand.TypeText -> {
                val ok = if (isDictationMode()) {
                    SahabAccessibilityService.appendText(command.text)
                } else {
                    SahabAccessibilityService.typeText(command.text)
                }
                saveStatus(if (ok) "أدخلت النص في الحقل النشط" else "افتح حقل الكتابة واضغط عليه أولاً")
            }
            SahabCommand.SendMessage -> {
                val targetPackage = SahabAccessibilityService.currentPackage().orEmpty()
                val pendingText = SahabAccessibilityService.readFocusedFieldText()
                    .orEmpty().trim()
                if (targetPackage.isBlank() || pendingText.isBlank()) {
                    saveStatus("لم أرسل شيئاً؛ يجب أن يكون هناك نص غير فارغ داخل حقل كتابة نشط.")
                    return
                }

                val sendKey = "SEND|$targetPackage|$pendingText"
                if (!RecentActionGuard.allow(sendKey, windowMillis = 1800L)) {
                    saveStatus("تجاهلت تكرار أمر الإرسال خلال لحظات قليلة.")
                    return
                }

                val beforeSignature = SahabAccessibilityService.currentScreenSignature()
                val accepted = SahabAccessibilityService.sendMessage()
                SahabDiagnostics.record(context, "EXPLICIT_SEND", accepted)
                if (!accepted) {
                    saveStatus("لم أضغط أي زر؛ لم أجد زر إرسال واحداً واضحاً مع بقاء حقل الكتابة نشطاً.")
                    return
                }

                saveStatus("نفذت ضغطة الإرسال مرة واحدة بناءً على طلبك. أتحقق من ظهور الرسالة...")
                handler.postDelayed({
                    val sameApp = SahabAccessibilityService.currentPackage() == targetPackage
                    val afterSignature = SahabAccessibilityService.currentScreenSignature()
                    val signatureChanged = afterSignature != null &&
                        afterSignature != beforeSignature
                    val textVisible = sameApp &&
                        SahabAccessibilityService.screenContainsText(pendingText)
                    val verified = sameApp && signatureChanged && textVisible
                    SahabDiagnostics.record(context, "EXPLICIT_SEND_VERIFIED", verified)
                    saveStatus(
                        if (verified) "تم الإرسال وظهر النص في شاشة التطبيق."
                        else "نُفذت ضغطة الإرسال مرة واحدة، لكن تعذر التحقق من ظهور الرسالة. راجع التطبيق؛ لن أعيد الإرسال تلقائياً."
                    )
                }, 900L)
            }
            is SahabCommand.MediaControl -> {
                val ok = SahabAccessibilityService.controlMedia(command.action)
                val label = when (command.action) {
                    SahabCommand.MediaAction.PLAY -> "استئناف التشغيل"
                    SahabCommand.MediaAction.PAUSE -> "إيقاف التشغيل مؤقتاً"
                    SahabCommand.MediaAction.MUTE -> "كتم الصوت"
                    SahabCommand.MediaAction.UNMUTE -> "إلغاء كتم الصوت"
                }
                saveStatus(if (ok) "نفذت: $label" else "لم أجد زر التحكم المناسب في التطبيق الحالي.")
            }
            is SahabCommand.PlayMusic -> {
                val opened = launchMusicSearch(command)
                val provider = when (command.provider) {
                    SahabCommand.MusicProvider.SPOTIFY -> "Spotify"
                    SahabCommand.MusicProvider.YOUTUBE_MUSIC -> "YouTube Music"
                    SahabCommand.MusicProvider.AUTO -> "تطبيق الموسيقى المتاح"
                }
                saveStatus(
                    if (opened) "فتحت البحث عن ${command.query} في $provider. اختر النتيجة لبدء التشغيل."
                    else "لم أتمكن من فتح تطبيق موسيقى يدعم البحث عن ${command.query}."
                )
            }
            SahabCommand.ReadScreen -> {
                SahabDiagnostics.record(context, "SCREEN_READ_REQUESTED")
                saveStatus("ألتقط الشاشة وأحلل النصوص العربية محلياً...")
                SahabAccessibilityService.readScreenWithOcr { result ->
                    saveStatus(if (result.isBlank()) "لم أستخرج نصاً واضحاً من الشاشة." else result)
                }
            }
            SahabCommand.ReadResults -> {
                val results = SahabAccessibilityService.readInteractiveResults()
                SahabDiagnostics.record(context, "READ_RESULTS", results.isNotEmpty())
                if (results.isEmpty()) {
                    saveStatus("لم أتعرف على نتائج تفاعلية واضحة في الشاشة الحالية.")
                } else {
                    val spokenResults = results.mapIndexed { index, label -> "${index + 1}: $label" }
                        .joinToString("؛ ")
                    saveStatus("النتائج الظاهرة: $spokenResults")
                }
            }
            SahabCommand.StartQuestionCapture -> {
                context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(SahabVoiceService.KEY_QUESTION_CAPTURE_MODE, true).apply()
                val launch = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_CAPTURE_QUESTION_PAGE
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                val opened = SahabAccessibilityService.launchIntent(launch)
                if (opened) {
                    saveStatus("وضع تصوير الأسئلة نشط. التقط الصفحة، وسأرسل النص إلى ChatGPT. قل السؤال التالي لتصوير صفحة أخرى، أو إنهاء وضع الأسئلة للخروج.")
                } else {
                    try {
                        context.startActivity(launch)
                        saveStatus("وضع تصوير الأسئلة نشط. التقط الصفحة، وسأرسل النص إلى ChatGPT.")
                    } catch (_: Exception) {
                        saveStatus("تعذر فتح الكاميرا من الخلفية. افتح سحاب ثم أعد الأمر.")
                    }
                }
            }
            SahabCommand.ImportQuestionImage -> {
                val launch = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_PICK_QUESTION_IMAGE
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                val opened = SahabAccessibilityService.launchIntent(launch)
                if (opened) saveStatus("اختر الصورة التي التقطتها؛ سأستخرج النص محلياً ثم أرسله إلى ChatGPT.")
                else try {
                    context.startActivity(launch)
                    saveStatus("اختر الصورة التي التقطتها؛ سأستخرج النص محلياً ثم أرسله إلى ChatGPT.")
                } catch (_: Exception) {
                    saveStatus("تعذر فتح اختيار الصور. افتح سحاب وقل: انسخ النص.")
                }
            }
            SahabCommand.StopQuestionCapture -> {
                context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(SahabVoiceService.KEY_QUESTION_CAPTURE_MODE, false).apply()
                saveStatus("أنهيت وضع تصوير الأسئلة.")
            }
            SahabCommand.OpenChatGPT -> {
                val ok = SahabAccessibilityService.launchApp("com.openai.chatgpt")
                saveStatus(if (ok) "طلبت فتح ChatGPT" else "تعذر فتح ChatGPT من الخلفية؛ افتحه يدوياً ثم تابع الأوامر.")
            }
            is SahabCommand.CallContact -> callContact(command.name)
            SahabCommand.StartDictation -> {
                if (SahabAccessibilityService.hasFocusedTextField()) {
                    setDictationMode(true)
                    saveStatus("وضع الإملاء مستمر. تكلم بشكل طبيعي، وسأضيف كلامك إلى الحقل. قل: إنهاء الإملاء لإيقافه.")
                } else {
                    saveStatus("اضغط أولاً على حقل الكتابة، ثم قل: ابدأ الإملاء.")
                }
            }
            SahabCommand.StopDictation -> {
                setDictationMode(false)
                saveStatus("انتهى وضع الإملاء. لن أكتب الكلام العادي بعد الآن.")
            }
            SahabCommand.ReturnToPreviousApp -> {
                val previousPackage = SahabAccessibilityService.previousAppPackage()
                if (previousPackage.isNullOrBlank()) {
                    saveStatus("لا يوجد تطبيق سابق حديث يمكن الرجوع إليه.")
                } else {
                    val matches = AppCatalog.findMatches(context, previousPackage, honorSavedChoice = false)
                    when {
                        matches.isEmpty() -> saveStatus("التطبيق السابق لم يعد متاحاً أو لم يعد ظاهراً في قائمة Android.")
                        matches.size > 1 -> saveStatus("وجدت أكثر من نسخة للتطبيق السابق. اختر النسخة المطلوبة من قائمة التطبيقات المثبتة.")
                        else -> {
                            val opened = AppCatalog.launch(context, matches.single())
                            if (opened == null) {
                                saveStatus("تعذر فتح التطبيق السابق في ملفه الأصلي.")
                            } else {
                                saveStatus("طلبت العودة إلى " + opened.label + " · " + opened.profileLabel + ". أتحقق من ظهوره...")
                                handler.postDelayed({
                                    val verified = SahabAccessibilityService.isPackageForeground(opened.packageName)
                                    SahabDiagnostics.record(context, "RETURN_PREVIOUS_APP", verified)
                                    saveStatus(if (verified) {
                                        "ظهر التطبيق السابق في المقدمة: " + opened.label + "."
                                    } else {
                                        "أرسلت طلب العودة إلى التطبيق السابق، لكن لم أتحقق من ظهوره. لم أفتح تطبيقاً بديلاً."
                                    })
                                }, 1000L)
                            }
                        }
                    }
                }
            }
            is SahabCommand.Navigate -> {
                val label = when (command.action) {
                    SahabCommand.Navigation.HOME -> "الشاشة الرئيسية"
                    SahabCommand.Navigation.BACK -> "الشاشة السابقة"
                    SahabCommand.Navigation.RECENTS -> "التطبيقات الأخيرة"
                }
                SahabAccessibilityService.navigateVerified(command.action) { accepted, changed ->
                    val event = when (command.action) {
                        SahabCommand.Navigation.HOME -> "NAV_HOME"
                        SahabCommand.Navigation.BACK -> "NAV_BACK"
                        SahabCommand.Navigation.RECENTS -> "NAV_RECENTS"
                    }
                    SahabDiagnostics.record(context, event, accepted && changed)
                    saveStatus(when {
                        !accepted -> "تعذر طلب الانتقال إلى $label."
                        changed -> "انتقلت إلى $label وتم التحقق من تغير الشاشة."
                        else -> "أرسلت أمر الانتقال إلى $label، لكن لم أتحقق من تغير الشاشة. لن أكرر الأمر تلقائياً."
                    })
                }
            }
            is SahabCommand.SystemStatus -> {
                val answer = when (command.kind) {
                    SahabCommand.SystemStatus.Kind.BATTERY -> SystemStatusHelper.batteryStatus(context)
                    SahabCommand.SystemStatus.Kind.TIME -> SystemStatusHelper.currentTime()
                }
                saveStatus(answer)
            }
            SahabCommand.ShowLearningSummary -> {
                saveStatus(SkillMemory.summary(context))
            }
            SahabCommand.ClearLearningMemory -> {
                SkillMemory.clear(context)
                SahabDiagnostics.record(context, "LEARNING_MEMORY_CLEARED")
                saveStatus("مسحت ذاكرة التعلم المحلية. سيبدأ سحاب جمع أدلة جديدة من الصفر.")
            }
            SahabCommand.ShowDiagnostics -> {
                saveStatus(SahabDiagnostics.recent(context))
            }
            SahabCommand.ClearDiagnostics -> {
                SahabDiagnostics.clear(context)
                saveStatus("مسحت سجل التشخيص المحلي.")
            }
            is SahabCommand.AcademicQuestion -> {
                val answer = AcademicKnowledge.answer(command.query)
                saveStatus(answer)
            }
            SahabCommand.StopListening -> stopListening()
            SahabCommand.CancelTask -> {
                incrementTaskGeneration()
                taskState.cancel()
                TaskCheckpointStore.clear(context)
                if (isActive()) {
                    setRecognitionResultHandled(false)
                    handler.postDelayed({
                        if (isActive() && !isRecognitionInProgress()) startRecognition()
                    }, 200L)
                }
                SahabDiagnostics.record(context, "TASK_CANCELLED")
                saveStatus("ألغيت المهمة الحالية بناءً على طلبك.")
            }
            SahabCommand.Unknown -> {
                if (isDictationMode()) {
                    val ok = SahabAccessibilityService.appendText(spoken)
                    if (!ok) {
                        setDictationMode(false)
                        saveStatus("توقف الإملاء لأن حقل الكتابة لم يعد نشطاً.")
                    } else {
                        saveStatus("تمت إضافة الكلام إلى النص.")
                    }
                }
            }
        }
    }

}
