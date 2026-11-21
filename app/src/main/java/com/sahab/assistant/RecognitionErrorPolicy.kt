package com.sahab.assistant

import android.speech.SpeechRecognizer

/**
 * Maps recoverable SpeechRecognizer failures to user guidance and retry timing.
 * Terminal language and permission failures remain explicit service decisions.
 */
internal object RecognitionErrorPolicy {

    fun failureMessage(error: Int): String? = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null
        SpeechRecognizer.ERROR_AUDIO ->
            "تعذر على مزود التعرف الوصول إلى الصوت من الميكروفون. تحقق من أذونات الميكروفون وعدم استخدامه حصرياً من تطبيق آخر."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "انقطع الاتصال بخدمة التعرف الصوتي أو انتهت مهلة الشبكة. سأعيد المحاولة."
        SpeechRecognizer.ERROR_SERVER ->
            "أعاد خادم التعرف الصوتي خطأ. تحقق من مزود Android وحاول مجدداً."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
            "محرك التعرف مشغول بجلسة أخرى؛ أنتظر حتى يصبح متاحاً."
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS ->
            "فرض مزود التعرف مهلة بسبب كثرة الطلبات؛ سأبطئ إعادة المحاولة."
        SpeechRecognizer.ERROR_CLIENT ->
            "أنهى Android جلسة التعرف من جهة العميل؛ سأعيد إنشاء الجلسة."
        else -> "تعثر محرك Android (رمز $error)؛ سأعيد محاولة الاستماع."
    }

    fun retryDelayMs(error: Int, defaultDelayMs: Long): Long = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> defaultDelayMs
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1800L
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> 5000L
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> 6000L
        else -> 1200L
    }
}
