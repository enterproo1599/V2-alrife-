# AGENTS.md — قواعد العمل والأدوار وبروتوكول التسليم

## 1. الأدوار الثلاثة في كل دورة بناء
كل خطوة تنفيذية تتبع التسلسل التالي بصرامة:
1. **المخطط (Planner — <= 10 أسطر)**: تحديد الهدف الدقيق للمرحلة والملفات المستهدفة والتكامل المطلوب.
2. **المنفذ (Builder)**: كتابة الكود الكامل دون أي اختصارات أو `TODO` أو دوال وهمية، مع فصل الطبقات (`ui/`, `domain/`, `data/`, `services/`).
3. **الناقد (Critic)**: مراجعة الكود لاكتشاف أي ثغرات أمنية، أخطاء تزامن، تسرب صلاحيات، تعارض مع `firestore.rules`، أو فقدان ميزات سابقة — ثم إصلاحها قبل الانتقال.

## 2. القواعد الهندسية الصارمة
- **لا حذف للميزات**: ممنوع حذف أو تبسيط أي ميزة مبنية في مرحلة سابقة.
- **حجم الملفات**: إبقاء كل ملف كود تحت ~300 سطر (وحد أقصى 500) عبر تقسيم النظريات والواجهات ومصادر البيانات إلى ملفات مستقلة واضحة.
- **الأمان والخصوصية**:
  - ممنوع وضع أي مفاتيح سرية (`GEMINI_API_KEY` أو `MAPS_API_KEY`) داخل الكود المصدري أو git؛ تمريرها عبر `local.properties` / CI Secrets. مفتاح المستخدم الاختياري يُحفظ مشفراً بـ Android Keystore داخل `DataStore` فقط على جهازه.
  - المصادقة السحابية حصراً عبر **Google Sign-In (`CredentialManager` + `GetSignInWithGoogleOption`)** (`ALLOW_ANON_CODE_LOGIN = false`)؛ يُحظر تماماً `signInAnonymously()` أو تسجيل الإيميل وكلمة المرور أو الدخول المحلي دون Google. أكواد الدعوة تُربط بحساب Google الموثق (الدور يأتي من الكود، لا من اختيار المستخدم)، والحساب `amerhussine9@gmail.com` هو `OWNER_EMAIL` (Super Admin).
  - إعادة الدخول دون اتصال (D2): بعد تحقق سحابي ناجح يُسمح بفتح الجلسة offline لمدة 14 يوماً من كاش العضوية الموثّق (uid/role/projectIds/scopedCompanyId/verifiedAt) فقط؛ لا دور من إدخال المستخدم.
  - الأدوار المعتمدة: `owner`, `owner_engineer` (مع قبول `site_eng` كـ alias قديم), `consultant`, `surveyor`, `contractor` (معزول بـ `scopedCompanyId`), `viewer`.
  - استدعاء `FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))` دائماً وعدم استخدام `(default)` أبداً.
  - استدعاء `configureAppCheck(this, intent)` كأول خطوة في `MainActivity.onCreate()` قبل الواجهة أو الـ ViewModels.
  - قاعدة Room: `exportSchema = true` مع `Migration` صريح لكل تعديل دون `fallbackToDestructiveMigration`.
  - قواعد Firestore: أي دور/مجموعة/حقل جديد يُضاف في `firestore.rules` ويُغطّى في `firestore.test.js` (emulator) ضمن نفس المرحلة.
- **الأسماء والتعريب**:
  - واجهة RTL عربية كاملة مع دعم التبديل للإنجليزية (`i18n-ready`) وتبديل شكل الأرقام (`123` / `١٢٣`) وأربع وضعيات مظهر (تلقائي / فاتح / داكن / تباين عالٍ).
  - الهوية المعتمدة حرفياً: `"الريف المصري"`, `"شركة تنمية الريف المصري الجديد"`, `"OFFICE OF PROF. DR. HASSAN MAHDY"`, `"ENG. AMR HUSSEIN EISSA"`, `"01032258579"`.
- **توافق المحطات والحسابات**:
  - تخزين المحطات بالأمتار الصحيحة (`Int` / `Long`).
  - عدم الاعتماد على صيغ الإكسيل المعرضة لـ `#REF!`؛ جميع الحسابات تتم في محرك Domain المختبر بوحدات اختبار JVM/Robolectric.
  - حساب تغطية القطاعات عبر **اتحاد الفترات (Interval Union)** لمنع الحساب المزدوج.

## 3. بروتوكول التسليم بين الجلسات (Handoff Protocol)
1. يقرأ أي نموذج أو جلسة جديدة ملف `PROJECT_STATE.md` ثم `Design.md` قبل أي تعديل.
2. يُحدّث `PROJECT_STATE.md` في نهاية كل مرحلة (<= 60 سطراً).
3. يُتحقق من البناء عبر `./gradlew :app:testDebugUnitTest :app:assembleDebug lint` (أو الاختبارات + البناء + الـ lint بالتسلسل) بعد كل مرحلة.
