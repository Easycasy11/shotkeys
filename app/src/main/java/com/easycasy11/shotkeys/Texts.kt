package com.easycasy11.shotkeys

import android.content.Context

/** Every user-facing string, Arabic and English. */
class Texts(lang: String) {
    val isArabic: Boolean = lang != "en"

    private fun t(ar: String, en: String): String = if (isArabic) ar else en

    // ---------- app
    val appName get() = t("لقطات", "ShotKeys")
    val tagline get() = t("التقط وعدّل وشارك في ثواني", "Capture, edit and share in seconds")

    // ---------- home
    val capture get() = t("التقط الشاشة", "Take a screenshot")
    val captureHint get() = t(
        "أندرويد هيسألك تسمح بالتقاط الشاشة — الرسالة دي من نظام التشغيل، مش من التطبيق.",
        "Android will ask you to allow screen capture — that dialog comes from the system, not from the app."
    )
    val gallery get() = t("المعرض", "Gallery")
    val settingsTitle get() = t("الإعدادات", "Settings")

    // ---------- capture
    val permissionTitle get() = t("إذن التصوير", "Screen capture permission")
    val permissionBody get() = t(
        "عشان التطبيق ياخد لقطة، أندرويد لازم يسألك مرة كل جلسة وتوافق على «بدء التسجيل الآن». " +
            "اللقطة بتتخزن على الموبايل بس، والتطبيق مش بيطلب إنترنت أصلًا فمستحيل يبعتها لأي حد.",
        "To take a screenshot, Android asks you once per session and you tap \"Start now\". " +
            "The shot is saved on the phone only — the app has no internet permission at all, so it cannot send it anywhere."
    )
    val permissionContinue get() = t("كمّل واسمح بالتصوير", "Continue and allow capture")
    val capturing get() = t("بياخد اللقطة…", "Capturing…")
    val captureFailed get() = t("مقدرتش آخد اللقطة، جرّب تاني.", "Couldn't capture the screen, please try again.")
    val sessionEnded get() = t(
        "جلسة التصوير انتهت (أندرويد بيقفلها لوحده). المرة الجاية هنطلب الإذن تاني.",
        "The capture session ended (Android closes it). We'll ask for permission again next time."
    )
    val needOverlay get() = t("لازم تسمح بصلاحية العرض فوق التطبيقات الأول.", "Allow \"Display over other apps\" first.")

    // ---------- settings rows
    val floatingTitle get() = t("زر عائم للالتقاط", "Floating capture button")
    val floatingDesc get() = t(
        "زر صغير بيفضل فوق أي تطبيق، دوس عليه ياخد لقطة على طول.",
        "A small button that stays on top of every app; tap it to capture right away."
    )
    val shakeTitle get() = t("الالتقاط بهز الموبايل", "Shake to capture")
    val shakeDesc get() = t(
        "هزة خفيفة بالموبايل تاخد لقطة. بيستهلك بطارية بسيطة جدًا لأن الحسّاس بيقف لوحده.",
        "A light shake takes a screenshot. It uses very little battery — the sensor only wakes on movement."
    )
    val notifTitle get() = t("زرار في الإشعار", "Notification button")
    val notifDesc get() = t(
        "الإشعار الثابت للخدمة فيه زرار «لقطة» بيتاخد بضغطة.",
        "The service notification has a Capture button, one tap away."
    )
    val overlayPermTitle get() = t("صلاحية «العرض فوق التطبيقات»", "\"Display over other apps\" permission")
    val overlayPermDesc get() = t(
        "الزر العائم محتاج الصلاحية دي عشان يبان فوق التطبيقات التانية. الصلاحية بتسمح للتطبيق يرسم زر صغير وبس — " +
            "مش بتخليه يقرأ اللي بتكتبه ولا يشوف حاجة تانية.",
        "The floating button needs this permission to appear above other apps. It only lets the app draw one small button — " +
            "it does not let it read what you type or see anything else."
    )
    val overlayGranted get() = t("الصلاحية مفعّلة", "Permission granted")
    val overlayMissing get() = t("الصلاحية غير مفعّلة", "Permission not granted")
    val grant get() = t("منح الصلاحية", "Grant permission")
    val notifPermMissing get() = t("الإشعارات مش مسموحة", "Notifications not allowed")
    val notifPermButton get() = t("السماح بالإشعارات", "Allow notifications")
    val langTitle get() = t("اللغة", "Language")
    val arabic get() = t("العربي", "Arabic")
    val english get() = t("الإنجليزي", "English")
    val themeTitle get() = t("الوضع الليلي", "Dark mode")
    val themeDesc get() = t("التبديل بين الواجهة الداكنة والفاتحة.", "Switch between the dark and light interface.")
    val aboutTitle get() = t("حول التطبيق", "About")
    val aboutDesc get() = t(
        "بدون إنترنت، بدون إعلانات، وبدون تتبع. كل لقطة بتتخزن على الموبايل بس، وتقدر تمسحها في أي وقت من المعرض.",
        "No internet, no ads, no tracking. Every screenshot stays on your phone, and you can delete it any time from the gallery."
    )
    val versionLabel get() = t("الإصدار", "Version")
    val telegramRow get() = t("قناتنا على تيليجرام", "Our Telegram channel")
    val telegramHint get() = t("تابعنا عشان أي تحديث جديد", "Follow for new updates")

    // ---------- scrolling capture (beta)
    val scrollTitle get() = t("لقطة طويلة (تجريبي)", "Scrolling capture (beta)")
    val scrollDesc get() = t(
        "التطبيق بيعمل تمرير لوحده ويجمع الصور في صورة طويلة واحدة. محتاج تفعّل «خدمة الوصول» من إعدادات أندرويد. " +
            "ده لسه تجريبي وبيشتغل أحسن مع الشاشات اللي بتتمرر بسلاسة.",
        "The app scrolls by itself and stitches the frames into one long image. It needs the Accessibility service enabled in Android settings. " +
            "This is still experimental and works best on screens that scroll smoothly."
    )
    val scrollEnable get() = t("تفعيل خدمة الوصول", "Enable accessibility service")
    val scrollReady get() = t("خدمة الوصول مفعّلة", "Accessibility service enabled")
    val scrollNotReady get() = t("خدمة الوصول مش مفعّلة", "Accessibility service not enabled")
    val scrollStart get() = t("ابدأ اللقطة الطويلة", "Start scrolling capture")
    val scrollExplain get() = t(
        "افتح الشاشة اللي عايز تلقطها، وبعد ٣ ثواني التطبيق هيبدأ يمرر لوحده. حرّك الموبايل مش مهم — سيبه في إيدك ثابت.",
        "Open the screen you want to capture; after 3 seconds the app starts scrolling by itself. Keep the phone still."
    )
    val scrollFailed get() = t("اللقطة الطويلة فشلت، جرّب شاشة تانية.", "The scrolling capture failed, try another screen.")

    // ---------- editor
    val editorTitle get() = t("تعديل اللقطة", "Edit screenshot")
    val toolArrow get() = t("سهم", "Arrow")
    val toolRect get() = t("مربع", "Box")
    val toolCircle get() = t("دايرة", "Circle")
    val toolText get() = t("نص", "Text")
    val toolBlur get() = t("تمويه", "Blur")
    val toolCrop get() = t("قص", "Crop")
    val undo get() = t("تراجع", "Undo")
    val save get() = t("حفظ", "Save")
    val share get() = t("مشاركة", "Share")
    val close get() = t("إغلاق", "Close")
    val applyCrop get() = t("تطبيق القص", "Apply crop")
    val textHint get() = t("اكتب النص هنا", "Type your text here")
    val ok get() = t("تمام", "OK")
    val cancel get() = t("إلغاء", "Cancel")
    val saved get() = t("اتحفظت في المعرض", "Saved to the gallery")
    val savedToDevice get() = t("اتحفظت في صور الموبايل", "Saved to your phone photos")
    val saveFailed get() = t("الحفظ فشل", "Saving failed")
    val shareTitle get() = t("شارك اللقطة", "Share screenshot")

    // ---------- gallery
    val galleryEmpty get() = t("مفيش لقطات لسه. اضغط «التقط الشاشة» وابدأ.", "No screenshots yet. Tap \"Take a screenshot\" to start.")
    val delete get() = t("حذف", "Delete")
    val deleteAsk get() = t("تحذف اللقطة دي؟", "Delete this screenshot?")
    val deleted get() = t("اتحذفت", "Deleted")

    // ---------- service notification
    val channelName get() = t("خدمة اللقطات", "Screenshot service")
    val notifServiceTitle get() = t("لقطات جاهزة", "ShotKeys is ready")
    val notifServiceBody get() = t("دوس «لقطة» عشان تاخد لقطة على طول", "Tap Capture to take a screenshot")
    val notifCapture get() = t("لقطة", "Capture")
    val notifStop get() = t("إيقاف", "Stop")
}

fun textsOf(context: Context): Texts = Texts(Prefs.lang(context))
