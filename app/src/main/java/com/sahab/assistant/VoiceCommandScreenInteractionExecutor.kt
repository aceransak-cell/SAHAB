package com.sahab.assistant

import android.content.Context

/**
 * Handles screen-target interaction commands and reports verified outcomes.
 * Kept separate from general command dispatch to isolate accessibility actions.
 */
internal class VoiceCommandScreenInteractionExecutor(
    private val context: Context,
    private val saveStatus: (String) -> Unit
) {
    private fun verifyScreenAction(
        action: String,
        actionKind: UniversalInteractionAction,
        accepted: Boolean,
        changed: Boolean
    ): ActionVerificationResult = VoiceTaskActionVerifier.classify(
        actionAccepted = accepted,
        postconditionVerified = if (changed) true else null,
        evidenceFresh = accepted,
        evidenceSource = ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE,
        reasonCode = when {
            !accepted -> "${action}_REJECTED"
            changed -> "${action}_SCREEN_CHANGED"
            else -> "${action}_CHANGE_UNCONFIRMED"
        },
        action = actionKind
    )

    fun execute(command: SahabCommand): Boolean {
        when (command) {
            is SahabCommand.Scroll -> {
                saveStatus("أنفذ التمرير وأتحقق من تحرك الشاشة...")
                SahabAccessibilityService.scrollCurrentScreenVerified(
                    command.direction, command.steps, command.fraction
                ) { accepted, changed ->
                    val verification = verifyScreenAction("SCROLL", UniversalInteractionAction.SCROLL, accepted, changed)
                    SahabDiagnostics.record(context, "SCROLL", verification.isVerifiedSuccess)
                    saveStatus(when {
                        !accepted -> "تعذر بدء التمرير. تحقق من خدمة إمكانية الوصول."
                        changed -> "تم التمرير وتغير محتوى الشاشة."
                        else -> "أرسلت إيماءة التمرير، لكن لم أتحقق من تغير الشاشة. لم أكررها تلقائياً."
                    })
                }
            }
            SahabCommand.TapReference -> {
                saveStatus("أتحقق من مرجعك إلى آخر عنصر على الشاشة الحالية...")
                SahabAccessibilityService.clickLastVerifiedTarget { accepted, changed ->
                    val verification = verifyScreenAction("REFERENCE_TAP", UniversalInteractionAction.CLICK, accepted, changed)
                    SahabDiagnostics.record(context, "REFERENCE_TAP", verification.isVerifiedSuccess)
                    saveStatus(when {
                        !accepted -> "لم أجد مرجعاً واضحاً وصالحاً على الشاشة الحالية. قل اسم العنصر أو اقرأ النتائج مجدداً."
                        changed -> "نفذت الإجراء على العنصر الذي أشرت إليه وتغيرت الشاشة."
                        else -> "أرسلت الضغط على العنصر المشار إليه، لكن لم أتحقق من تغير الشاشة. لن أكرره تلقائياً."
                    })
                }
            }
            is SahabCommand.Tap -> {
                saveStatus("أبحث عن العنصر في شجرة Android؛ وإذا غاب اسمه، ألتقط الشاشة وأستخدم OCR تلقائياً قبل محاولة تحديد زر حيّ قابل للنقر.")
                SahabAccessibilityService.clickScreenElementVerified(command.target) { accepted, changed ->
                    val verification = verifyScreenAction("ELEMENT_TAP", UniversalInteractionAction.CLICK, accepted, changed)
                    SahabDiagnostics.record(context, "ELEMENT_TAP", verification.isVerifiedSuccess)
                    saveStatus(when {
                        !accepted -> "لم أجد هدفاً فريداً قابلاً للنقر؛ فشل التعرف النصي أو لم يطابق OCR عنصراً حياً في الشاشة الحالية."
                        changed -> "ضغطت على العنصر وتغيرت الشاشة."
                        else -> "أرسلت الضغط، لكن لم أتحقق من تغير الشاشة. لن أكرر الإجراء تلقائياً."
                    })
                }
            }
            is SahabCommand.TapOrdinal -> {
                saveStatus("أتحقق من العناصر المرئية قبل اختيار العنصر رقم ${command.index + 1}...")
                SahabAccessibilityService.clickScreenOrdinalVerified(command.index) { accepted, changed ->
                    val verification = verifyScreenAction("ORDINAL_TAP", UniversalInteractionAction.CLICK, accepted, changed)
                    SahabDiagnostics.record(context, "ORDINAL_TAP", verification.isVerifiedSuccess)
                    saveStatus(when {
                        !accepted -> "لم أجد نتيجة مناسبة للترتيب المطلوب؛ لم أنفذ ضغطاً عشوائياً."
                        changed -> "تغيرت الشاشة بعد اختيار العنصر رقم ${command.index + 1}."
                        else -> "أرسلت الضغط على العنصر رقم ${command.index + 1}، لكن لم أستطع تأكيد تغير الشاشة. لن أكرر الضغط تلقائياً."
                    })
                }
            }
            is SahabCommand.LongPress -> {
                SahabAccessibilityService.longPressScreenElementVerified(command.target) { accepted, changed ->
                    val verification = verifyScreenAction("LONG_PRESS", UniversalInteractionAction.LONG_PRESS, accepted, changed)
                    SahabDiagnostics.record(context, "LONG_PRESS", verification.isVerifiedSuccess)
                    saveStatus(when {
                        !accepted -> "لم أجد العنصر المطلوب للضغط المطول."
                        changed -> "نفذت الضغط المطول وتغيرت الشاشة."
                        else -> "أرسلت الضغط المطول، لكن لم أتحقق من تغير الشاشة. لن أكرره تلقائياً."
                    })
                }
            }
            is SahabCommand.Drag -> {
                SahabAccessibilityService.dragScreenElementsVerified(command.source, command.destination) { accepted, changed ->
                    val verification = verifyScreenAction("DRAG", UniversalInteractionAction.DRAG, accepted, changed)
                    SahabDiagnostics.record(context, "DRAG", verification.isVerifiedSuccess)
                    saveStatus(when {
                        !accepted -> "لم أتعرف على موضعي العنصرين للسحب."
                        changed -> "نفذت السحب وتغيرت الشاشة."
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
                SahabAccessibilityService.navigateVerified(command.action) { accepted, changed ->
                    val event = when (command.action) {
                        SahabCommand.Navigation.HOME -> "NAV_HOME"
                        SahabCommand.Navigation.BACK -> "NAV_BACK"
                        SahabCommand.Navigation.RECENTS -> "NAV_RECENTS"
                    }
                    val verification = verifyScreenAction(event, UniversalInteractionAction.NAVIGATE, accepted, changed)
                    SahabDiagnostics.record(context, event, verification.isVerifiedSuccess)
                    saveStatus(when {
                        !accepted -> "تعذر طلب الانتقال إلى $label."
                        changed -> "انتقلت إلى $label وتم التحقق من تغير الشاشة."
                        else -> "أرسلت أمر الانتقال إلى $label، لكن لم أتحقق من تغير الشاشة. لن أكرر الأمر تلقائياً."
                    })
                }
            }
            else -> return false
        }
        return true
    }
}
