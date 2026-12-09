# Design.md — منصة متابعة الاستلامات والتنفيذ الهندسي (متعددة المشاريع)

## 1. الرؤية المعمارية والمبادئ الحاكمة (Architecture & North Star)

- **المنصة**: تطبيق أندرويد أصلي (`Kotlin` + `Jetpack Compose` + `Material 3`) يعمل بمنهجية **Offline-First** (قاعدة محلية `Room` + طابور تغييرات `SyncQueue`) مع **مزامنة سحابية تلقائية لحظية بدون تدخل من المستخدم** عبر `Firebase Firestore` و`Firebase Auth`، متصل مباشرةً بـ **لوحة ويب حية (Companion Web Dashboard HTML/JS)** تتحدّث وتُزامن جميع الأجهزة فورياً عند أي استلام أو تعديل.
- **تعدد المشاريع المطلق (Multi-Project Isolation)**:
  - كل سجل بيانات يحتوي على `projectId`؛ لا توجد أي بيانات أو شركات أو طرق أو أوزان مكتوبة بشكل جامد في الواجهة أو المحرك.
  - **يبدأ التطبيق فارغاً تماماً (Empty State النظيف)** بناءً على طلب المستخدم ("مش عايز قوالب عايز التطبيق فاضى وانا املاه بالمشروع الى انا عايزه")، مع معالج إنشاء مشروع ذكي يتعرف تلقائياً على الطرق والأحواض والشركات من ملفات `KMZ / KML / DXF / CSV / Excel / WhatsApp .txt`.
- **لا نسخة iOS**: التركيز الكامل على أندرويد + لوحة الويب المتصلة (التي تعمل من أي متصفح كمبيوتر أو هاتف آخر).

```text
┌─────────────────────────────────────────────────────────────────────────┐
│             واجهة المستخدم (Jetpack Compose M3 - Arabic RTL)            │
│  [الشاشة الافتتاحية A] ──► [تسجيل Google / طرق أخرى + أكواد الدخول]    │
│  التبويبات: [الرئيسية] [الخريطة] [الأصول/القطاعات] [الاستلامات] [الإعدادات]│
└───────────────────────────────┬─────────────────────────────────────────┘
                                │ (ViewModels + StateFlow)
┌───────────────────────────────▼─────────────────────────────────────────┐
│                    طبقة المجال (Domain Engine)                          │
│  1. محرك المحطات والاتحاد (Chainage Integer Meters + Interval Union)     │
│  2. محرك الأوزان والتقارير القابلة للتخصيص (بدون أخطاء #REF!)           │
│  3. الذكاء الملفاتي (KMZ / DXF / CSV / Excel / WhatsApp .txt Parser)    │
│  4. محرك التطبيع والأسماء المستعارة (Arabic Folding + Company Aliases)  │
│  5. محرك المقترحات الذكي المقيد (AiProposal JSON + Auto-Sync Dispatch) │
└───────────────┬───────────────────────────────┬─────────────────────────┘
                │                               │
┌───────────────▼───────────────┐   ┌───────────▼─────────────────────────┐
│ التخزين المحلي (Room + Queue) │   │ عتاد الموقع والملفات (Hardware/IO)  │
│ • Room DB + SyncQueue (LWW)   │   │ • GNSS NMEA 0183 (Bluetooth / USB)  │
│ • DataStore (Prefs & User Key)│   │ • CameraX (GPS/Station Stamp)       │
│                               │   │ • Android Share Intent (.txt/.kmz)  │
└───────────────┬───────────────┘   └─────────────────────────────────────┘
                │ (مزامنة تلقائية فورية عند توفر الشبكة - Zero User Tap)
┌───────────────▼─────────────────────────────────────────────────────────┐
│         السحابة المشتركة (Firebase Auth + Firestore + App Check)        │
│    • قواعد حماية صارمة لكل مشروع (Security Rules / RLS)                │
│    • Firebase AI Logic (Gemini 4 Hydrogen / 3.5 Flash-Lite) أو Key مخصص │
└───────────────┬─────────────────────────────────────────────────────────┘
                │ (قراءة/كتابة لحظية onSnapshot من المتصفح)
┌───────────────▼─────────────────────────────────────────────────────────┐
│         كود صفحة الويب الحية (Embedded/Hosted Web Sync Dashboard)       │
│  ملف HTML/JS متكامل جاهز للنسخ في موقع/بلوج/استضافة يتزامن تلقائياً   │
└─────────────────────────────────────────────────────────────────────────┘
```

---

## 2. الهوية البصرية والشاشات (Visual Brand & Screens)

### الشاشة الافتتاحية والهوية الفنية ("الدخلة الممتازة" + لوجو حرف A)
- **شعار التطبيق (`Logo A`)**: أيقونة تكيفية وهندسية مخصصة على شكل حرف **`A`** مبني بخطوط طرق ومناسيب مساحية ذهبية (`#D99B26` / `#F59E0B`) فوق خلفية أردوازية هندسية عميقة (`#0F172A` / `#1E293B`).
- **شعارات الكلمات المزخرفة (Calligraphic Emblem Cartouches)**: تُرسم الأسماء المعتمدة داخل إطارات شعارية احترافية (Cartouche Frames) بخطوط `Aref Ruqaa` / `Amiri` و`Cairo` مع نقوش هندسية في شاشة البداية وترويسة التقارير:
  - `مكتب أ.د/ حسن مهدى للإستشارات الهندسية`
  - `شركة الريف المصرى للتنمية`
  - `تنفيذ م/ عمرو حسين عيسى` (`01032258579`)

### خريطة الشاشات (Navigation Destinations)
1. **SplashScreen (`splash`)**: أنيميشن ظهور شعار حرف `A` وتكشف الشعارات الهندسية مع حالة التهيئة.
2. **AuthScreen (`auth`)**:
   - زر أساسي: **تسجيل الدخول بحساب Google** (`CredentialManager` + `GetSignInWithGoogleOption`).
   - زر بارز: **طرق أخرى (`Other Access Methods`)**: إدخال **كود دعوة المشروع/الدور (`Access Code`)** للانضمام الفوري بعد التوثيق السحابي، أو وضع العمل الميداني المحلي بكود محلي مؤقت.
3. **ProjectsHubScreen (`projects`)**: مبدّل المشاريع (`Project Switcher`) + معالج **"إنشاء مشروع جديد"** (إدخال الاسم والبيانات أو البدء الفوري من استيراد KMZ/DXF/CSV/WhatsApp).
4. **DashboardScreen (`dashboard` — التبويب ١)**: نسبة الإنجاز الموزونة، مقارنة الشركات/العقود، ملخص الطلبات، ومؤشر حالة المزامنة التلقائية مع الموقع السحابي (`Live Auto-Sync`).
5. **MapScreen (`map` — التبويب ٢)**: خريطة تفاعلية بالـ `Canvas` + إحداثيات GPS/GNSS الحية، عرض مسارات الطرق الملونة حسب الطبقات (`form` أزرق، `g1` كهرماني، `g2` أخضر، المتبقي أحمر)، بطاقة تفاصيل الطريق، وتصدير **KMZ** حسب الجمهور (شركة / مهندس / مكتب استشاري) مطابق لـ `build_kmz.py`.
6. **AssetsSectionsScreen (`assets` — التبويب ٣)**: قائمة الطرق أو الأحواض، كشف التداخلات بين الفترات مع زر حل بضغطة واحدة (**دمج / إبقاء / تقسيم**)، ومركز الاستيراد الذكي (`KMZ/KML/DXF/CSV/Excel/WhatsApp .txt`).
7. **RequestsCameraScreen (`requests` — التبويب ٤)**: طلبات الاستلام (`Requests`)، قوائم الفحص (`Checklist`)، الاختبارات المعملية، الكاميرا الميدانية بختم الوقت والموقع والـ Chainage، واستقبال مشاركات الواتساب مباشرة.
8. **SettingsAndToolsScreen (`settings` — التبويب ٥)**:
   - تحكم شامل في التطبيق (تغيير اسم التطبيق، بيانات المكتب/العميل/الشعارات، اللغة والأرقام `123`/`١٢٣`).
   - إعدادات المشروع (CRS مثل `EPSG:32636`، بنود العمل والأوزان الموزونة القابلة للتعديل، تفعيل/إخفاء الموديولات).
   - **أكواد دخول الفريق (`Access Codes Generator`)**: توليد ونسخ أكواد لكل الأدوار (`مالك`, `استشاري`, `مهندس موقع`, `مهندس مساحة`, `مقاول`, `قارئ`).
   - **إعدادات الذكاء الاصطناعي (`AI Settings`)**: اختيار المزود (`Firebase AI Logic المدمج بدون مفتاح` أو `إدخال Google Gemini API Key مخصص`) مع فتح نافذة المساعد الذكي العارف بكل بيانات المشروع.
   - **بوابة المزامنة والموقع المتصل (`Web Dashboard Code`)**: حالة المزامنة التلقائية + زر نسخ/تصدير صفحة الويب الحية المتصلة بـ Firestore + محول أجهزة المساحة `GNSS NMEA` وعارض الـ CAD/DXF وتصدير `PDF A4 Landscape`.

---

## 3. نموذج البيانات (ERD) وعزل المشاريع

| الكيان (Entity) | الحقول الأساسية | العلاقة ودور `projectId` |
| :--- | :--- | :--- |
| `organizations` | `id`, `name`, `phone`, `ownerUid` | الكيان الأعلى للمكتب الاستشاري |
| `projects` | `id`, `orgId`, `name`, `assetKind (road\|basin\|custom)`, `crsEpsg`, `clientName`, `consultantName`, `engineerCredit`, `workItemsJson`, `defaultWeightsJson`, `modulesJson`, `updatedAt` | يحدد هوية المشروع بالكامل؛ لا شيء ثابت في الكود |
| `project_members` | `id`, `projectId`, `userUid`, `email`, `displayName`, `role`, `scopedCompanyId`, `createdAt` | يتحكم بصلاحية الوصول لكل مشروع |
| `invite_codes` | `code` (6-8 أحرف), `projectId`, `role`, `scopedCompanyId`, `label`, `active`, `createdBy`, `expiresAt` | أكواد الدخول السريعة للأعضاء في "طرق أخرى" |
| `companies` | `id`, `projectId`, `canonicalName`, `aliasesJson`, `colorHex` | تطبيع أسماء الشركات ومنع التكرار |
| `contracts` | `id`, `projectId`, `companyId`, `name`, `contractLengthM`, `startDate`, `durationDays`, `endDate`, `weightsOverrideJson` | عدة عقود لنفس الشركة داخل مشروع واحد |
| `assets` | `id`, `projectId`, `contractId`, `code`, `assetKind`, `targetLengthM`, `capacityM3`, `zone`, `geometryWgs84Json`, `dxfPartsJson` | طرق (`MR1`, `MR5 LINK 2`) أو أحواض (`zone293`) |
| `sections` | `id`, `projectId`, `contractId`, `assetId`, `workItemKey`, `fromM` (Int), `toM` (Int), `volumeOrCount`, `status`, `workDate`, `dedupHash`, `confidence`, `note`, `fieldTimestampsJson`, `updatedAt`, `updatedBy` | قطاعات منجزة؛ حساب الطول عبر اتحاد الفترات فقط |
| `requests` | `id`, `projectId`, `assetId`, `companyId`, `workItemKey`, `fromM`, `toM`, `status`, `checklistJson`, `notes`, `requestedBy`, `reviewedBy`, `updatedAt` | طلبات الاستلام وقوائم التحقق |
| `tests` | `id`, `projectId`, `requestId`, `assetId`, `testType`, `chainageM`, `resultValue`, `passed`, `testedAt` | اختبارات معملية (CBR / دمك) |
| `attachments` | `id`, `projectId`, `parentType`, `parentId`, `localPath`, `remoteUrl`, `lat`, `lng`, `utmText`, `chainageM`, `capturedAt` | صور الموقع المختومة |
| `survey_points` | `id`, `projectId`, `assetId`, `pointNo`, `eastX`, `northY`, `elevZ`, `code`, `source`, `updatedAt` | نقاط المساحة (NMEA / CSV / DXF) |
| `equipment_registers` | `id`, `projectId`, `contractId`, `equipmentType`, `count`, `reportDate` | سجل المعدات بالموقع |
| `financials` | `id`, `projectId`, `contractId`, `certificateNo`, `amount`, `status`, `issuedDate` | المستخلصات المالية |
| `ai_proposals` | `id`, `projectId`, `promptText`, `proposalJson`, `impactLevel`, `status`, `createdBy`, `approvedBy`, `createdAt` | أوامر ومقترحات AI بعد المعاينة |
| `audit_logs` | `id`, `projectId`, `entityType`, `entityId`, `action`, `diffJson`, `actorUid`, `timestamp` | سجل تدقيق غير قابل للتعديل |
| `sync_queue` (محلي) | `id`, `projectId`, `collection`, `docId`, `op`, `payloadJson`, `fieldTimestampsJson`, `retryCount`, `status` | طابور المزامنة التلقائية في الخلفية |

---

## 4. مصفوفة الصلاحيات وعزل البيانات (RLS / Firestore Security Rules)

| المجموعة | Owner (المالك) | Consultant (الاستشاري) | SiteEng / Surveyor | Contractor (المقاول) | Viewer (قارئ) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `projects` | قراءة / إنشاء / تعديل / حذف | قراءة / تعديل المشروع | قراءة مشاريعه فقط | قراءة مشاريعه فقط | قراءة فقط |
| `project_members` & `invite_codes` | إدارة كاملة + إصدار الأكواد | عرض فقط | عرض فقط | ممنوع | عرض فقط |
| `companies` & `contracts` | إدارة كاملة | قراءة ومراجعة | قراءة فقط | قراءة عقده فقط | قراءة فقط |
| `financials` | إدارة كاملة | قراءة ومراجعة | ممنوع | قراءة عقده فقط | ممنوع |
| `sections` & `requests` & `tests` | إدارة كاملة | اعتماد / رفض / تعديل | إنشاء وتعديل ميداني | إنشاء/قراءة لشركته فقط | قراءة فقط |
| `survey_points` & `attachments` | إدارة كاملة | قراءة وتعديل | إضافة وتعديل وقراءة | إضافة لطلبه فقط | قراءة فقط |
| `ai_proposals` | اعتماد الكبرى وتطبيق الصغرى | معاينة وتطبيق الصغرى | إنشاء ومعاينة الصغرى | ممنوع | ممنوع |
| `audit_logs` | قراءة فقط (بلا حذف) | قراءة فقط | قراءة سجله | ممنوع | ممنوع |

- جميع قواعد الحماية تُنفذ في `firestore.rules` مع التحقق من `request.auth != null`، ومنع أي استعلام غير مقيد بالعضوية (`memberUids`) أو `projectId`.
- الحقول الحساسة تتحقق من `request.resource.data.updatedAt <= request.time` وتوافق الأنواع 1:1 مع نماذج Kotlin.

---

## 5. آلية المزامنة التلقائية والموقع المتصل (Zero-Friction Auto-Sync)

1. **كتابة محلية فورية (Room)**: بمجرد الضغط على "حفظ قطاع" أو "اعتماد طلب" أو استيراد رسالة واتساب، يُحفظ التغيير محلياً في أقل من 50ms وتنعكس كل الحسابات والخرائط فوراً.
2. **دفع تلقائي صامت (`AutoSyncCoordinator`)**: يراقب تغييرات `sync_queue` والشبكة، ويرفع التعديلات فوراً إلى `Firestore` مع `fieldTimestamps` لتطبيق **Per-Field Last-Write-Wins (LWW)** وكتابة سجل `AuditLog`.
3. **استقبال لحظي (`Snapshot Listeners`)**: أي تعديل من جهاز آخر أو من **موقع الويب المتصل** ينزل تلقائياً لبقية الأجهزة ويُحدّث `Room` والواجهة بدون أي زر تحديث أو تدخل من المستخدم.
4. **كود صفحة الويب الحية (`WebSyncPortalGenerator`)**: يولّد التطبيق من داخل الإعدادات ملف `index.html` مكتفي ذاتياً (RTL عربي + متصل بنفس قاعدة Firestore + Google Auth) يمكن وضعه في أي موقع/استضافة/مدونة لمتابعة المشاريع وتعديل القطاعات ومزامنتها فوراً مع كل هواتف الموقع.

---

## 6. الافتراضات والقيود التقنية والبدائل (Assumptions & Constraints)

### الافتراضات (Assumptions)
1. **البداية الفارغة**: يفتح التطبيق بدون أي مشاريع جاهزة مملوءة، مع توفر معالج ذكي لاستيراد ملفات المشروع (`KMZ`, `DXF`, `CSV`, `Excel`, `WhatsApp .txt`) أو إنشائه يدوياً من الصفر.
2. **الأرقام والإحداثيات الافتراضية**: الأرقام الافتراضية إنجليزية (`123`) ونظام الإحداثيات الافتراضي (`EPSG:32636` UTM 36N)، وكلاهما قابل للتغيير من الإعدادات.
3. **الأوزان الافتراضية للطرق**: عند اختيار نوع أصول "طرق" في معالج المشروع، تُقترح الأوزان المرجعية (`5/5/30/30/10/5/10/5%`) مع حرية تعديلها بالكامل لكل مشروع ولكل عقد.
4. **تشغيل الذكاء الاصطناعي**: يعمل افتراضياً عبر `Firebase.ai` (بدون الحاجة لمفتاح) مع وجود خانة اختيارية في الإعدادات لإدخال `Gemini API Key` خاص بالمستخدم.
5. **أجهزة المساحة**: محول `GNSS NMEA 0183` يدعم البلوتوث الكلاسيكي (SPP) وUSB Serial مع محاكي مدمج لاختبار الجمل (`$GPGGA`, `$GPRMC`) بدون جهاز فعلي.

### القيود التقنية والبدائل الواقعية
- **نسخة iOS**: مستبعدة بناءً على قرار المستخدم (وتتطلب Xcode/macOS على أي حال)؛ البديل لمستخدمي الآيفون هو فتح **موقع الويب الحي المتصل**.
- **قراءة مجموعات واتساب الخاصة بالخفاء**: قيود أمان Android تمنع سحب رسائل واتساب الخاصة تلقائياً؛ البديل التنفيذي الكامل هو **مشاركة ملف المحادثة `.txt` أو النص مباشرة للتطبيق** (`Share Intent`) ليحلله المحرك آلياً بنفس الصيغ الموجودة في ملفات المشروع المرفقة (بما فيها المحطات المعكوسة مثل `500+0 ل 000+1`، طبقات الردم السالبة `-0.25`، والأحواض `zone293`).
- **إضافة طابعات جديدة للنظام**: يتم توليد تقارير **PDF A4 Landscape** مطابقة للطباعة العربية وتُمرّر لخدمة الطباعة القياسية في أندرويد.
