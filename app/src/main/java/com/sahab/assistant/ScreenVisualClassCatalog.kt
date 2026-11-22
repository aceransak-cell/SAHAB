package com.sahab.assistant

/**
 * Stable 300-class vocabulary for Sahab's on-device GUI perception stack.
 *
 * This is a taxonomy and label/alias registry, not a claim that a trained
 * detector already recognizes all 300 classes. Runtime recognition must be
 * supplied by a validated detector and/or semantic grounding evidence.
 */
internal data class ScreenVisualClass(
    val id: String,
    val category: String,
    val labelAr: String,
    val labelEn: String,
    val aliases: Set<String>,
    val priority: Int
)

internal object ScreenVisualClassCatalog {
    private data class Group(
        val code: String,
        val category: String,
        val priority: Int,
        val entries: List<String>
    )

    private val groups = listOf(
        Group(
            code = "NAV",
            category = "navigation",
            priority = 1,
            entries = listOf(
                "back|رجوع",
                "close|إغلاق",
                "home|الرئيسية",
                "menu|القائمة",
                "more|المزيد",
                "search|بحث",
                "settings|الإعدادات",
                "profile|الملف الشخصي",
                "notifications|الإشعارات",
                "help|مساعدة",
                "refresh|تحديث",
                "share|مشاركة",
                "download|تنزيل",
                "upload|رفع",
                "attachment|مرفق",
                "camera|كاميرا",
                "gallery|معرض الصور",
                "microphone|ميكروفون",
                "send|إرسال",
                "edit|تعديل",
                "forward|تقديم",
                "next|التالي",
                "previous|السابق",
                "expand|توسيع",
                "collapse|طي"
            )
        ),
        Group(
            code = "COM",
            category = "communication",
            priority = 1,
            entries = listOf(
                "phone_call|مكالمة هاتفية",
                "video_call|مكالمة فيديو",
                "message|رسالة",
                "chat|محادثة",
                "email|بريد إلكتروني",
                "contacts|جهات الاتصال",
                "add_contact|إضافة جهة اتصال",
                "group_chat|محادثة جماعية",
                "mute|كتم الصوت",
                "unmute|إلغاء الكتم",
                "speaker|مكبر الصوت",
                "earpiece|سماعة المكالمات",
                "headphones|سماعات الرأس",
                "call_end|إنهاء المكالمة",
                "call_answer|الرد على المكالمة",
                "call_decline|رفض المكالمة",
                "voicemail|بريد صوتي",
                "dialpad|لوحة الاتصال",
                "video_toggle|تشغيل أو إيقاف الفيديو",
                "screen_share|مشاركة الشاشة",
                "chat_attachment|إرفاق في المحادثة",
                "read_receipt|حالة القراءة",
                "typing_indicator|مؤشر الكتابة",
                "presence_online|متصل",
                "presence_offline|غير متصل"
            )
        ),
        Group(
            code = "MED",
            category = "media",
            priority = 2,
            entries = listOf(
                "play|تشغيل",
                "pause|إيقاف مؤقت",
                "stop|إيقاف",
                "record|تسجيل",
                "volume_up|رفع الصوت",
                "volume_down|خفض الصوت",
                "volume_mute|كتم الوسائط",
                "fullscreen|ملء الشاشة",
                "captions|ترجمة مرئية",
                "subtitles|ترجمة مكتوبة",
                "brightness|سطوع",
                "picture_in_picture|صورة داخل صورة",
                "cast|بث إلى شاشة",
                "live|بث مباشر",
                "rewind|إرجاع",
                "fast_forward|تقديم سريع",
                "skip_next|تخطي التالي",
                "skip_previous|تخطي السابق",
                "playlist|قائمة تشغيل",
                "shuffle|تشغيل عشوائي",
                "repeat|تكرار",
                "equalizer|معادل صوت",
                "audio_track|مسار صوتي",
                "video_quality|جودة الفيديو",
                "speed|سرعة التشغيل"
            )
        ),
        Group(
            code = "ACT",
            category = "content_actions",
            priority = 2,
            entries = listOf(
                "favorite|مفضلة",
                "like|إعجاب",
                "dislike|عدم إعجاب",
                "comment|تعليق",
                "copy|نسخ",
                "paste|لصق",
                "cut|قص",
                "delete|حذف",
                "archive|أرشفة",
                "save|حفظ",
                "print|طباعة",
                "scan|مسح ضوئي",
                "qr_code|رمز QR",
                "bookmark|إشارة مرجعية",
                "undo|تراجع",
                "redo|إعادة",
                "select_all|تحديد الكل",
                "clear|مسح المحتوى",
                "report|إبلاغ",
                "block|حظر",
                "unblock|إلغاء الحظر",
                "pin|تثبيت",
                "unpin|إلغاء التثبيت",
                "sort|ترتيب",
                "filter|تصفية"
            )
        ),
        Group(
            code = "INP",
            category = "input_forms",
            priority = 1,
            entries = listOf(
                "text_field|حقل نص",
                "password_field|حقل كلمة مرور",
                "search_field|حقل بحث",
                "checkbox|مربع اختيار",
                "radio_button|اختيار دائري",
                "switch|مفتاح تشغيل",
                "slider|منزلق",
                "dropdown|قائمة منسدلة",
                "date_picker|اختيار تاريخ",
                "time_picker|اختيار وقت",
                "number_field|حقل أرقام",
                "email_field|حقل بريد",
                "phone_field|حقل هاتف",
                "multiline_field|حقل متعدد الأسطر",
                "submit_button|زر إرسال نموذج",
                "reset_button|إعادة تعيين نموذج",
                "form_button|زر نموذج",
                "clear_field|مسح الحقل",
                "show_password|إظهار كلمة المرور",
                "hide_password|إخفاء كلمة المرور",
                "keyboard|لوحة مفاتيح",
                "keyboard_enter|مفتاح إدخال",
                "keyboard_backspace|مفتاح حذف",
                "keyboard_shift|مفتاح تبديل الأحرف",
                "keyboard_language|تغيير لغة لوحة المفاتيح"
            )
        ),
        Group(
            code = "LAY",
            category = "layout_controls",
            priority = 2,
            entries = listOf(
                "button|زر",
                "floating_action_button|زر عائم",
                "tab|تبويب",
                "tab_bar|شريط تبويبات",
                "navigation_bar|شريط تنقل",
                "bottom_navigation|تنقل سفلي",
                "top_app_bar|شريط علوي",
                "toolbar|شريط أدوات",
                "card|بطاقة",
                "list_item|عنصر قائمة",
                "grid_item|عنصر شبكة",
                "dialog|نافذة حوار",
                "bottom_sheet|لوحة سفلية",
                "popup_menu|قائمة منبثقة",
                "tooltip|تلميح",
                "snackbar|رسالة مؤقتة",
                "progress_bar|شريط تقدم",
                "spinner|مؤشر تحميل",
                "scrollbar|شريط تمرير",
                "drag_handle|مقبض سحب",
                "separator|فاصل",
                "accordion|قسم قابل للطي",
                "carousel|عارض شرائح",
                "pagination|ترقيم صفحات",
                "chip|شارة اختيار"
            )
        ),
        Group(
            code = "SYS",
            category = "system_device",
            priority = 1,
            entries = listOf(
                "wifi|واي فاي",
                "mobile_network|شبكة الهاتف",
                "battery|بطارية",
                "bluetooth|بلوتوث",
                "airplane_mode|وضع الطيران",
                "location_gps|خدمات الموقع",
                "screen_lock|قفل الشاشة",
                "unlock|فتح القفل",
                "flashlight|مصباح يدوي",
                "rotation_lock|قفل الدوران",
                "do_not_disturb|عدم الإزعاج",
                "hotspot|نقطة اتصال",
                "data_saver|توفير البيانات",
                "power|الطاقة",
                "restart|إعادة التشغيل",
                "screenshot|لقطة شاشة",
                "screen_recording|تسجيل الشاشة",
                "cast_device|جهاز بث",
                "nfc|اتصال قريب المدى",
                "usb|اتصال USB",
                "sim_card|بطاقة SIM",
                "storage|مساحة التخزين",
                "permissions|أذونات التطبيق",
                "app_info|معلومات التطبيق",
                "system_settings|إعدادات النظام"
            )
        ),
        Group(
            code = "WEB",
            category = "browser_web",
            priority = 2,
            entries = listOf(
                "browser_tab|علامة تبويب متصفح",
                "new_tab|تبويب جديد",
                "close_tab|إغلاق التبويب",
                "address_bar|شريط العنوان",
                "reload_page|إعادة تحميل الصفحة",
                "stop_loading|إيقاف التحميل",
                "browser_back|رجوع المتصفح",
                "browser_forward|تقدم المتصفح",
                "browser_home|الصفحة الرئيسية للمتصفح",
                "web_menu|قائمة الموقع",
                "site_navigation|تنقل الموقع",
                "hyperlink|رابط",
                "external_link|رابط خارجي",
                "web_form|نموذج ويب",
                "cookie_consent|موافقة ملفات الارتباط",
                "download_indicator|مؤشر التنزيل",
                "reader_mode|وضع القراءة",
                "translate_page|ترجمة الصفحة",
                "find_on_page|بحث داخل الصفحة",
                "desktop_site|موقع سطح المكتب",
                "bookmark_page|حفظ الصفحة",
                "history|السجل",
                "private_browsing|تصفح خاص",
                "secure_site|موقع آمن",
                "captcha|اختبار تحقق"
            )
        ),
        Group(
            code = "PAY",
            category = "commerce_payments",
            priority = 2,
            entries = listOf(
                "cart|سلة التسوق",
                "add_to_cart|إضافة للسلة",
                "checkout|إتمام الشراء",
                "buy_now|شراء الآن",
                "price|السعر",
                "discount|خصم",
                "coupon|قسيمة خصم",
                "payment_card|بطاقة دفع",
                "wallet|محفظة",
                "bank_transfer|تحويل بنكي",
                "cash|نقد",
                "payment_confirm|تأكيد الدفع",
                "payment_cancel|إلغاء الدفع",
                "receipt|إيصال",
                "invoice|فاتورة",
                "shipping|الشحن",
                "delivery|التوصيل",
                "tracking|تتبع الطلب",
                "return|إرجاع منتج",
                "refund|استرداد مبلغ",
                "subscription|اشتراك",
                "renewal|تجديد",
                "billing_address|عنوان الفوترة",
                "currency|العملة",
                "secure_payment|دفع آمن"
            )
        ),
        Group(
            code = "FIL",
            category = "productivity_files",
            priority = 2,
            entries = listOf(
                "document|مستند",
                "folder|مجلد",
                "file|ملف",
                "new_document|مستند جديد",
                "new_folder|مجلد جديد",
                "rename|إعادة تسمية",
                "move|نقل",
                "duplicate|إنشاء نسخة",
                "cloud_sync|مزامنة سحابية",
                "offline_file|ملف دون اتصال",
                "spreadsheet|جدول بيانات",
                "presentation|عرض تقديمي",
                "pdf|ملف PDF",
                "attachment_preview|معاينة مرفق",
                "calendar|تقويم",
                "event|حدث",
                "task|مهمة",
                "checklist|قائمة مهام",
                "reminder|تذكير",
                "alarm|منبه",
                "timer|مؤقت",
                "clock|ساعة",
                "calculator|آلة حاسبة",
                "notes|ملاحظات",
                "voice_note|ملاحظة صوتية"
            )
        ),
        Group(
            code = "MAP",
            category = "maps_travel",
            priority = 2,
            entries = listOf(
                "map|خريطة",
                "current_location|موقعي الحالي",
                "destination|وجهة",
                "directions|اتجاهات",
                "route|مسار",
                "navigation_start|بدء الملاحة",
                "navigation_stop|إيقاف الملاحة",
                "zoom_in|تكبير الخريطة",
                "zoom_out|تصغير الخريطة",
                "map_layers|طبقات الخريطة",
                "compass|بوصلة",
                "traffic|حركة المرور",
                "transit|نقل عام",
                "walking|المشي",
                "cycling|الدراجة",
                "driving|القيادة",
                "parking|موقف سيارات",
                "nearby_places|أماكن قريبة",
                "place_marker|علامة موقع",
                "distance|المسافة",
                "arrival_time|وقت الوصول",
                "departure_time|وقت المغادرة",
                "flight|رحلة جوية",
                "hotel|فندق",
                "ticket|تذكرة"
            )
        ),
        Group(
            code = "ACC",
            category = "accessibility_feedback",
            priority = 1,
            entries = listOf(
                "accessibility|إمكانية الوصول",
                "screen_reader|قارئ الشاشة",
                "magnification|تكبير الشاشة",
                "high_contrast|تباين عال",
                "font_size|حجم الخط",
                "caption_settings|إعدادات التسميات",
                "voice_access|التحكم الصوتي",
                "hearing_support|مساعدة السمع",
                "touch_assistant|مساعد اللمس",
                "success_state|حالة نجاح",
                "error_state|حالة خطأ",
                "warning_state|حالة تحذير",
                "info_state|حالة معلومات",
                "empty_state|حالة فارغة",
                "loading_state|حالة تحميل",
                "offline_state|حالة عدم اتصال",
                "retry|إعادة المحاولة",
                "cancel|إلغاء",
                "confirm|تأكيد",
                "deny|رفض",
                "allow|سماح",
                "feedback|إرسال ملاحظات",
                "support|الدعم الفني",
                "privacy|الخصوصية",
                "security|الأمان"
            )
        )
    )

    val all: List<ScreenVisualClass> = groups.flatMap { group ->
        group.entries.mapIndexed { index, encoded ->
            val parts = encoded.split('|', limit = 2)
            require(parts.size == 2) { "Invalid visual class definition: $encoded" }
            val english = parts[0]
            val arabic = parts[1]
            ScreenVisualClass(
                id = "${group.code}_${(index + 1).toString().padStart(3, '0')}",
                category = group.category,
                labelAr = arabic,
                labelEn = english.replace('_', ' '),
                aliases = setOf(english, english.replace('_', ' '), arabic)
                    .map { normalize(it) }.toSet(),
                priority = group.priority
            )
        }
    }

    private val byId = all.associateBy { it.id }
    private val byAlias = all.flatMap { item ->
        item.aliases.map { alias -> alias to item }
    }.groupBy({ it.first }, { it.second })

    init {
        require(all.size == 300) { "Sahab visual taxonomy must contain exactly 300 classes" }
        require(byId.size == all.size) { "Duplicate Sahab visual class IDs" }
        require(groups.all { it.entries.size == 25 }) { "Each visual category must contain 25 classes" }
    }

    fun findById(id: String): ScreenVisualClass? = byId[id.trim().uppercase()]

    /**
     * Resolves only exact normalized aliases. Fuzzy matching is intentionally
     * excluded here because it can turn a vague phrase into a wrong tap target.
     */
    fun findExactAlias(value: String): List<ScreenVisualClass> =
        byAlias[normalize(value)].orEmpty()

    fun inCategory(category: String): List<ScreenVisualClass> =
        all.filter { it.category.equals(category.trim(), ignoreCase = true) }

    fun highPriority(): List<ScreenVisualClass> = all.filter { it.priority == 1 }

    /**
     * Converts an exact catalog label into the detector's canonical English
     * target phrase. Unknown or compound phrases are preserved unchanged;
     * this method never guesses by fuzzy similarity.
     */
    fun visualQueryForTarget(value: String): String {
        val matches = findExactAlias(value)
        return matches.singleOrNull()?.labelEn ?: value.trim()
    }

    private fun normalize(value: String): String =
        value.trim().lowercase()
            .replace(Regex("\\s+"), " ")
            .replace('ـ', ' ')
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .trim()
}
