# Solar2Matter A50 Pro HMI — Android APK Project (V10)

مشروع تطبيق Android أصلي (Kotlin + WebView) لتحويل جهاز **Samsung Galaxy A50** إلى وحدة شاشة طاولة/جدارية احترافية لنظام **Solar2Matter V10**.

## الميزات الأصلية داخل الـ APK
- شاشة كاملة حقيقية (`Immersive Sticky Fullscreen`) + إبقاء الشاشة مضاءة (`FLAG_KEEP_SCREEN_ON`).
- تحكم حقيقي بسطوع الشاشة العتادي (`Hardware Brightness`) + تعتيم تلقائي إلى `3%` بوضع الساعة الليلية لحماية شاشة `Super AMOLED`.
- اكتشاف تلقائي لعناوين الماستر (`ESP32-S3`) ووحدة الإنفرتر (`ESP32-C6`) عبر **`UDP 4210`** بضغطة زر.
- قراءة حقيقية لنسبة شحن بطارية الموبايل وحرارتها (`°C`) مع تنبيه عند السخونة أو انخفاض الشحن.
- نطق صوتي أصلي (`Android TextToSpeech`) بالعربية والإنجليزية بدون قيود المتصفح.
- تسجيل تلقائي كعقدة `Desk` داخل أسطول الماستر + تحويل احتياطي مباشر لوحدة `C6` عند غياب الماستر.
- خيار التشغيل التلقائي عند إعادة تشغيل الموبايل (`BootReceiver`).

## أسرع طريقة لتوليد ملف `.apk` بدون تثبيت Android Studio (عبر GitHub Actions)
1. أنشئ مستودعاً (Repository) جديداً على GitHub (يمكن أن يكون خاصاً Private).
2. فك ضغط هذا الملف وارفع جميع محتويات مجلد `Solar2Matter_A50_APK` (بما فيها مجلد `.github`) إلى المستودع.
3. ادخل تبويب **Actions** ← انتظر ~دقيقتين حتى يكتمل البناء (`Build Solar2Matter A50 APK`).
4. نزّل ملف **`Solar2Matter_A50_Pro_HMI_APK`** من قسم **Artifacts** في أسفل الصفحة، فك ضغطه وثبّت **`Solar2Matter_A50_Pro_HMI_V10.apk`** مباشرة على الـ Galaxy A50!

## البناء محلياً عبر Android Studio
1. افتح مجلد `Solar2Matter_A50_APK` في **Android Studio**.
2. انتظر انتهاء Gradle Sync، ثم من القائمة العليا: **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
