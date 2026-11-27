package com.sahab.assistant

import android.content.Context

/**
 * Handles screen-target interaction commands through typed action outcomes.
 * Dispatch acceptance is kept separate from verified postconditions.
 */
internal class VoiceCommandScreenInteractionExecutor(
    private val context: Context,
    private val saveStatus: (String) -> Unit
) {
    fun execute(command: SahabCommand): Boolean {
        when (command) {
            is SahabCommand.Scroll -> {
                saveStatus("أنفذ التمرير وأتحقق من تحرك الشاشة...")
                SahabAccessibilityService.scrollCurrentScreenVerifiedResult(
                    command.direction, command.steps, command.fraction
                ) { result ->
                    SahabDiagnostics.record(context, "SCROLL", result.isVerifiedSuccess)
                    saveStatus(when {
                        !result.actionAccepted -> "تعذر بدء التمرير. تحقق من خدمة إمكانية الوصول."
                        result.isVerifiedSuccess -> "تم التمرير وتغير محتوى الشاشة."
                        else -> "أرسلت إيماءة التمرير، لكن لم أتحقق من تغير الشاشة. لم أكررها تلقائياً."
                    })
                }
            }
            SahabCommand.TapReference -> {
                saveStatus("أتحقق من مرجعك إلى آخر عنصر على الشاشة الحالية...")
                SahabAccessibilityService.clickLastVerifiedTargetResult { result ->
                    SahabDiagnostics.record(context, "REFERENCE_TAP", result.isVerifiedSuccess)
                    saveStatus(when {
                        !result.actionAccepted -> "لم أجد مرجعاً واضحاً وصالحاً على الشاشة الحالية. قل اسم العنصر أو اقرأ النتائج مجدداً."
                        result.isVerifiedSuccess -> "نفذت الإجراء على العنصر الذي أشرت إليه وتحققت من تغير حالته."
                        else -> "أرسلت الضغط على العنصر المشار إليه، لكن لم أتحقق من تغير حالته. لن أكرره تلقائياً."
                    })
                }
            }
            is SahabCommand.Tap -> {
                val intendedPackage = SahabAccessibilityService.currentPackage()
                saveStatus("أنتظر ظهور العنصر في التطبيق الحالي ثم أعيد تحديده قبل النقر...")
                SahabAccessibilityService.clickScreenElementWhenAvailableVerifiedResult(
                    target = command.target,
                    expectedPackage = intendedPackage
                ) { result ->
                    SahabDiagnostics.record(context, "ELEMENT_TAP", result.isVerifiedSuccess)
                    saveStatus(when {
                        !result.actionAccepted -> "لم يظهر هدف فريد قابل للنقر ضمن المهلة أو تغيّر التطبيق الحالي؛ لم أنقر على عنصر بديل."
                        result.isVerifiedSuccess -> "ضغطت على العنصر وتحققت من تغير حالته."
                        else -> "أرسلت الضغط، لكن لم أتحقق من تغير حالة العنصر. لن أكرر الإجراء تلقائياً."
                    })
                }
            }
            is SahabCommand.TapOrdinal -> {
                saveStatus("أتحقق من العناصر المرئية قبل اختيار العنصر رقم ${command.index + 1}...")
                SahabAccessibilityService.clickScreenOrdinalVerifiedResult(command.index) { result ->
                    SahabDiagnostics.record(context, "ORDINAL_TAP", result.isVerifiedSuccess)
                    saveStatus(when {
                        !result.actionAccepted -> "لم أجد نتيجة مناسبة للترتيب المطلوب؛ لم أنفذ ضغطاً عشوائياً."
                        result.isVerifiedSuccess -> "تغيرت الشاشة بعد اختيار العنصر رقم ${command.index + 1}."
                        else -> "أرسلت الضغط على العنصر رقم ${command.index + 1}، لكن لم أستطع تأكيد تغير الشاشة. لن أكرر الضغط تلقائياً."
                    })
                }
            }
            is SahabCommand.LongPress -> {
                SahabAccessibilityService.longPressScreenElementVerifiedResult(command.target) { result ->
                    SahabDiagnostics.record(context, "LONG_PRESS", result.isVerifiedSuccess)
                    saveStatus(when {
                        !result.actionAccepted -> "لم أجد العنصر المطلوب للضغط المطول."
                        result.isVerifiedSuccess -> "نفذت الضغط المطول وتغيرت الشاشة."
                        else -> "أرسلت الضغط المطول، لكن لم أتحقق من تغير الشاشة. لن أكرره تلقائياً."
                    })
                }
            }
            is SahabCommand.Drag -> {
                SahabAccessibilityService.dragScreenElementsVerifiedResult(command.source, command.destination) { result ->
                    SahabDiagnostics.record(context, "DRAG", result.isVerifiedSuccess)
                    saveStatus(when {
                        !result.actionAccepted -> "لم أتعرف على موضعي العنصرين للسحب."
                        result.isVerifiedSuccess -> "نقلت العنصر إلى موضع الوجهة وتحققت من وصوله إليها."
                        else -> "أرسلت السحب، لكن لم أتحقق من تغير الشاشة. لن أكررها تلقائياً."
                    })
                }
            }
            SahabCommand.ReadScreen -> {
                SahabDiagnostics.record(context, "SCREEN_READ_REQUESTED")
                saveStatus("أقرأ عناصر Android وأحلل النص الظاهر في نافذة التطبيق...")
                SahabAccessibilityService.readScreenWithOcr { result ->
                    val readable = result.isNotBlank() &&
                        !result.contains("خدمة إمكانية الوصول غير مفعلة")
                    SahabDiagnostics.record(context, "SCREEN_READ_COMPLETED", readable)
                    saveStatus(
                        if (result.isBlank()) {
                            "لم أجد نصاً قابلاً للقراءة في الشاشة الحالية."
                        } else {
                            result
                        }
                    )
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
            is SahabCommand.Navigate -> {
                val label = when (command.action) {
                    SahabCommand.Navigation.HOME -> "الشاشة الرئيسية"
                    SahabCommand.Navigation.BACK -> "الشاشة السابقة"
                    SahabCommand.Navigation.RECENTS -> "التطبيقات الأخيرة"
                }
                SahabAccessibilityService.navigateVerifiedResult(command.action) { result ->
                    val event = when (command.action) {
                        SahabCommand.Navigation.HOME -> "NAV_HOME"
                        SahabCommand.Navigation.BACK -> "NAV_BACK"
                        SahabCommand.Navigation.RECENTS -> "NAV_RECENTS"
                    }
                    SahabDiagnostics.record(context, event, result.isVerifiedSuccess)
                    saveStatus(when {
                        !result.actionAccepted -> "تعذر طلب الانتقال إلى $label."
                        result.isVerifiedSuccess -> "وصلت إلى $label وتحققت من وجهة الانتقال."
                        else -> "أرسلت أمر الانتقال إلى $label، لكن لم أتحقق من الوجهة المقصودة. لن أكرر الأمر تلقائياً."
                    })
                }
            }
            else -> return false
        }
        return true
    }
}
