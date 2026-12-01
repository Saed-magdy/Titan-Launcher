# Titan Cockpit Launcher - Changelog

## Release v2.1.9 — 2026-12-02

### العربية (Arabic)

#### أبرز الميزات والتحسينات
- **تحديث شامل لراديو السيارة والتشغيل التلقائي:**
  - تطوير تجربة راديو السيارة مع تصفح المحطات والمفضلة وتحسين جودة التشغيل والتنقل.
  - **تشغيل تلقائي فوري** بمجرد اختيار أي مقطع أو تبديل مصدر الصوت (الراديو، البلوتوث، الملفات المحلية، راديو الإنترنت، التطبيقات الخارجية) دون الحاجة للضغط على زر التشغيل.
  - **تشغيل متواصل لقوائم فلاشة USB والمجلدات:** عند اختيار مجلد وتشغيله، ينتقل المشغّل تلقائياً إلى المجلد التالي بعد انتهاء المقاطع حتى تشغيل جميع المجلدات بالترتيب.
- **منظومة التنبيهات ومساعدة السائق:**
  - **تنبيه انخفاض الوقود:** خفض صوت الموسيقى مؤقتاً أثناء نطق التنبيه الصوتي لتجنب تداخل الأصوات، وإضافة زر **"تذكير لاحقاً (كتم للرحلة)"** لإيقاف تكرار التنبيه خلال الرحلة الحالية حتى التزود بالوقود.
  - **كارت وتنبيه ضغط الإطارات (TPMS):** تحسين أبعاد صورة السيارة العلوية داخل كارت ضغط الإطارات لتظهر بشكل متناسق غير مضغوط من الجانبين، وإضافة رسم توضيحي في نافذة التحذير يضيء **علامة ضغط الإطارات (TPMS) المجاورة للإطار المتأثر باللون الأحمر** مع دعم خفض صوت الموسيقى وقت النطق.
  - **تنبيه تجاوز السرعة:** تنبيه مرئي فوري بمجرد تخطي السرعة المحددة (ويختفي فوراً عند النزول عنها)، تليه نغمة تنبيه متكررة بعد `1.5` ثانية دون خفض الموسيقى، ثم تنبيه صوتي ناطق مع خفض صوت الموسيقى عند الاستمرار فوق الحد لمدة `4` ثوانٍ مع فترة تهدئة قابلة للاختيار (`30` / `60` / `120` ثانية). كما تمت إضافة خيار التبديل بين **السرعة المحددة** أو **السرعة القانونية للطريق عبر Radarbot**.
  - **حماية فتح الشنطة:** السماح بفتح الشنطة فقط عند توقف السيارة تماماً (`0 كم/س`) مع بقاء الفتح متاحاً على وضع `N` أو `P` أثناء التوقف.
- **كمبيوتر الرحلة والطقس والواجهة:**
  - **كمبيوتر الرحلة:** عرض **متوسط السرعة** و**أقصى سرعة** في كل من الرحلة A والرحلة B، مع خيار **التصفير التلقائي للرحلة A بعد التوقف لأكثر من ساعتين**.
  - **الطقس في شريط الحالة:** زيادة المسافة بين التاريخ وأيقونة الطقس، والاحتفاظ بآخر قراءة محفوظة في وضع عدم الاتصال بشفافية هادئة بدلاً من اختفائها، مع إمكانية الضغط على الطقس لعرض توقعات اليوم (العظمى/الصغرى واحتمال المطر ووقت آخر تحديث).
- **النظام والذاكرة والتحديثات والنسخ الاحتياطي:**
  - **تنظيف الذاكرة (RAM):** عرض تفاصيل الذاكرة المحرَّرة والمتاحة بعد التنظيف (مثل المساحة المحرَّرة بالميجابايت والمتبقي من إجمالي الجيجابايت)، وإتاحة اختيار تطبيقات إضافية في **قائمة الاستثناءات** لإبقائها مفتوحة أثناء التنظيف.
  - **النسخ الاحتياطي والاستعادة:** تضمين محطات الراديو المفضلة وإعدادات التشخيص وتطبيقات استثناء الذاكرة داخل ملف النسخة الاحتياطية.
  - **التحديثات داخل التطبيق:** عرض رقم الإصدار الحالي بجانب زر فحص التحديثات، وعرض ملاحظات الإصدار الجديد وشريط نسبة مئوية أوضح أثناء التحميل.
  - **إصلاحات اللمس والتوقيت:** منع تحريك نوافذ السيارة ثلاثية الأبعاد عند الضغط على النوافذ المنبثقة فوقها، وتحسين حماية التوقيت بدون إنترنت دون فرض منطقة زمنية خاطئة تلقائياً.

---

### English

#### Highlights & Improvements
- **Car Radio Overhaul, Instant Auto-Play & Continuous USB Folders:**
  - Enhanced Car Radio browsing, station favorites sync, and source responsiveness.
  - **Immediate Auto-Play:** Selecting any track or switching audio sources (Car Radio, Bluetooth, USB/Local Files, Internet Radio, External Apps) now starts playback automatically without pressing Play.
  - **Continuous Cross-Folder USB Playback:** Finishing a folder automatically queues and plays the next folders in sequence.
- **Driver Alerts & Safety:**
  - **Low-Fuel Alert:** Added navigation audio ducking during spoken alerts and a **"Mute for trip"** option that silences repeated warnings for the current trip until refuelling.
  - **TPMS Card & Warning:** Fixed the top-down car graphic aspect proportions inside the TPMS card so it is no longer horizontally compressed, and added a 4-corner diagram inside the warning popup that highlights the **TPMS icon next to the affected tyre in red** with audio ducking for spoken alerts.
  - **Speed Alert:** Immediate visual alert as soon as the limit is exceeded (and cleared immediately upon slowing down), repeated beep after `1.5s` without ducking, spoken warning with audio ducking after `4s` sustained overspeed, configurable voice cooldown (`30s` / `60s` / `120s`), and selectable **Fixed Limit** vs **Adaptive Road Limit (via Radarbot)** mode.
  - **Trunk Safety Interlock:** Trunk release now requires strictly `0 km/h` (still usable in `N` or `P` when stationary).
- **Trip Computer & Status Bar Weather:**
  - **Trip Computer:** Added **Avg Speed** and **Max Speed** rows for Trip A & Trip B plus an optional toggle to **auto-reset Trip A after 2 hours parked**.
  - **Status Bar Weather:** Added clearer spacing between the date and weather, kept cached offline readings visible with dimmed opacity instead of hiding them, and made the weather indicator tappable to show today's High/Low, rain chance, and last update time.
- **System, Memory, Backup & Updater:**
  - **RAM Cleanup & Protected Apps:** Clear All now reports freed MB alongside `Free / Total GB`, and Settings lets you pick custom apps to keep open during RAM cleanup.
  - **Extended Backup & Restore:** Backups now also include favorite/hidden radio stations, diagnostics preferences, and RAM exclusion apps.
  - **In-App Updater:** Displays the current version badge next to Check for Updates, clear download percentage progress, and release notes inside the update dialog.
  - **Touch & Offline Clock Fixes:** Prevented modal taps over the 3D car view from moving the 3D windows, and refined offline clock/timezone protection without silently falling back to a default zone.

---

## Release v2.1.8 — 2026-12-01

### العربية (Arabic)

#### أبرز التحسينات والإصلاحات
- **حل مشكلة تجمّد الشاشة عند تشغيل أو تبديل مصادر الصوت:** تمت معالجة مشكلة التجمّد المفاجئ التي كانت تظهر أحياناً أثناء تشغيل الراديو أو الانتقال بين مصادر الصوت (راديو السيارة، البلوتوث، الموسيقى، التطبيقات الخارجية)، مع بداية تشغيل أسرع وأكثر سلاسة للواجهة.
- **نظام جديد للإبلاغ عن المشاكل والتشخيص التلقائي:**
  - يمكنك الآن إرسال بلاغ بأي مشكلة مباشرة من **الإعدادات ← الدعم وتقارير الأخطاء** مع إمكانية كتابة وصف مختصر ومراجعة ما سيتم إرساله قبل الإرسال.
  - في حال تجمّد الواجهة أو توقف التطبيق بشكل مفاجئ، يمكن للتطبيق إرسال تقرير تلقائي يساعدنا على اكتشاف المشكلة وإصلاحها بسرعة.
  - في حالة عدم وجود إنترنت في السيارة، يُحفظ البلاغ تلقائياً ويُرسل بمجرد عودة الاتصال.
- **تحكم كامل بالخصوصية:**
  - تظهر رسالة تعريفية واضحة عند أول تشغيل تتيح لك إبقاء التقارير التلقائية مفعّلة أو إيقافها فوراً.
  - يمكنك في أي وقت تفعيل أو إيقاف التقارير التلقائية أو لقطات الشاشة من الإعدادات.
  - عند إرسال بلاغ يدوي، تظهر لك لقطة الشاشة أولاً ولك حرية اختيار إرفاقها أو إرسال البلاغ بدون صورة.
  - يتم تنقية البيانات تلقائياً قبل الإرسال لحماية خصوصيتك، ولا يتم جمع جهات الاتصال أو الرسائل أو الموقع أو كلمات المرور.
- **دعم كامل للغات:** واجهة البلاغات والخصوصية مترجمة بالكامل بالعربية والإنجليزية والروسية مع دعم الاتجاه من اليمين إلى اليسار للغة العربية.

---

### English

#### Highlights & Fixes
- **Fixed Screen Freeze When Starting or Switching Audio Sources:** Resolved the occasional interface freeze when opening the car radio or switching between audio sources (Car Radio, Bluetooth, Local Music, External Apps), making startup and audio switching noticeably smoother.
- **New In-App Problem Reporting & Automatic Diagnostics:**
  - You can now report any issue directly from **Settings → Support & Error Reports**, write a short note, and review the summary before sending.
  - If the screen ever freezes or the app closes unexpectedly, Titan Launcher can automatically send a brief diagnostic report to help us fix issues faster.
  - If the car is offline, reports are saved safely and sent automatically once internet returns.
- **Full Privacy Control:**
  - A clear one-time notice on first launch lets you keep automatic reports on or turn them off immediately.
  - You can toggle automatic reports and automatic screenshots on or off anytime in Settings.
  - For manual reports, you can preview the screenshot first and choose whether to include it or send the report without a screenshot.
  - Personal details are automatically scrubbed before sending, and contacts, messages, location, or passwords are never collected.
- **Full Multilingual Support:** The reporting screens and privacy notice are fully available in Arabic (with RTL layout), English, and Russian.

---

## Release v2.1.7 — 2026-11-26

### أولاً: اللغة العربية

#### 1. منظومة التنبيهات الذكية ومساعدة السائق
- **تنبيه انخفاض الوقود:** إظهار رسالة تحذير واضحة على الشاشة مع إمكانية تفعيل التنبيه الصوتي عند نزول مستوى الوقود عن النسب المحددة (المضبوطة افتراضياً على `25%` و`15%` مع قابلية تعديلها بسهولة من الإعدادات)، بالإضافة إلى زر سريع للبحث عن أقرب محطة وقود عبر تطبيق الملاحة.
- **تنبيه ضغط الإطارات الذكي:** إضافة رسالة تحذير وتنبيه صوتي اختياري فور رصد السيارة أي خلل في ضغط الإطارات، مع زر **"شاشة ضبط الإطارات"** للانتقال المباشر إلى شاشة فحص وإعادة ضبط الإطارات، وتصفير حالة التحذير تلقائياً بعد إجراء إعادة الضبط.
- **تنبيه تجاوز السرعة:** إضافة تنبيه مرئي وصوتي قابل للتخصيص لإعلام السائق عند تجاوز حد السرعة المحدد من الإعدادات.

#### 2. كمبيوتر الرحلة وحساب استهلاك وتكلفة الوقود
- إتاحة شاشة **كمبيوتر الرحلة (الرحلة A والرحلة B)** بمجرد الضغط على بطاقة استهلاك الوقود في الشاشة الرئيسية، لعرض المسافة المقطوعة، ووقت القيادة، وكمية الوقود المستهلك، ومتوسط الاستهلاك، مع إمكانية إدخال سعر لتر الوقود لحساب تكلفة كل رحلة وتصفير كل رحلة بشكل مستقل.

#### 3. حفظ التوقيت المحلي والطقس والنسخ الاحتياطي للإعدادات
- **حفظ التوقيت المحلي بدون إنترنت:** إضافة خيار في الإعدادات لتثبيت التوقيت المحلي للسيارة (`تلقائي`، `شتوي +2`، `صيفي +3`، `+4`) ومنع رجوع الساعة تلقائياً إلى التوقيت الصيني عند انقطاع الاتصال بالإنترنت.
- **حالة الطقس على الشاشة الرئيسية:** إضافة خيار لعرض درجة الحرارة وحالة الطقس الحالية حسب المدينة التي يختارها المستخدم عند توفر الإنترنت.
- **النسخ الاحتياطي واستعادة الإعدادات:** إمكانية حفظ جميع إعدادات الواجهة والتفضيلات الشخصية وأزرار الاختصارات في ملف أو على فلاشة خارجية، واستعادتها بضغطة واحدة في أي وقت.

#### 4. تحسينات راديو السيارة وأزرار التحكم والمظهر العام
- معالجة واستعادة التشغيل الكامل والمستقر لراديو السيارة (`FM / AM`) مع ضمان خروج الصوت فوراً عند التنقل بين المصادر وتحسين البحث وحفظ المحطات.
- ضبط استجابة أزرار التقديم والترجيع في الشاشة والمقود بحيث تؤدي الضغطة الواحدة إلى الانتقال للمقطع التالي أو السابق بشكل طبيعي، بينما يؤدي الضغط المطوّل إلى التمرير السريع (`±10 ثوانٍ`) في المصادر الداعمة لذلك.
- تحسين سرعة وثبات عودة الشاشة الرئيسية والمجسم ثلاثي الأبعاد للسيارة تلقائياً بعد إغلاق جميع التطبيقات من قائمة التطبيقات المفتوحة، مع إعادة التظليل الداكن (`فاميه`) للزجاج الخلفي فقط بما يطابق السيارة الحقيقية والحفاظ على وضوح الزجاج الأمامي والجانبي.

---

### Second: English

#### 1. Smart Safety Alerts and Driver Assistance
- **Low Fuel Warning:** Added a clear on-screen popup alert with optional voice notifications when the fuel level drops to two customizable thresholds (defaulting to `25%` and `15%`), along with a quick button to locate nearby petrol stations in your navigation app.
- **Smart Tyre Pressure Warning:** Added a dedicated warning popup and optional voice alert tailored to the vehicle's tyre monitoring system whenever an abnormal tyre condition is reported, featuring a direct **"TPMS Screen"** shortcut button to inspect and reset the system, with automatic alert clearing once reset.
- **Customizable Speed Alert:** Added a configurable speed-limit alert with an on-screen banner and optional voice warning when driving above your chosen speed threshold.

#### 2. Dual Trip Computer and Fuel Cost Tracker
- Added an interactive **Trip Computer (`Trip A` & `Trip B`)** accessible directly by tapping the fuel economy card on the main screen, displaying trip distance, driving time, fuel consumed, average consumption, and optional trip cost based on your entered fuel price, with independent reset controls for each trip.

#### 3. Offline Local Time Guard, Live Weather, and Settings Backup
- **Keep Local Time Offline:** Added a setting to lock the head unit to your local time zone (`Auto`, `UTC+2`, `UTC+3`, `UTC+4`) and prevent the clock from reverting to China time whenever the car loses internet connectivity.
- **Main Screen Weather:** Added an optional live weather and temperature readout on the home screen based on your manually selected city when connected to the internet.
- **Settings Backup & Restore:** Added one-tap backup and restore so you can export all launcher settings, layouts, and quick-access shortcuts to storage or a USB drive and restore them anytime.

#### 4. Car Radio, Media Controls, and Visual Refinements
- Restored full `FM / AM` Car Radio stability, smooth station scanning, and instant sound output across source switches.
- Corrected Next/Previous control behavior from both the screen and steering wheel buttons so a single tap skips tracks normally, while press-and-hold fast-forwards or rewinds (`±10 seconds`) on supported media sources.
- Added automatic instant recovery of the home screen and 3D vehicle view after using "Clear All" in recent apps, and restored the factory-style dark smoked tint on the rear tailgate glass while keeping the front and side windows clear.

---

## Release v2.1.6 – 2026-11-25

### أولاً: اللغة العربية

#### 1. تحسينات المجسم ثلاثي الأبعاد والمقصورة الداخلية
- توحيد درجة الشفافية لزجاج الأبواب الأربعة والمثلثات الخلفية من الداخل والخارج لضمان مظهر بصري متناسق من جميع زوايا الرؤية.
- معالجة الفراغات الهيكلية ودمج الأجزاء التكميلية مباشرة داخل الشبكات الثابتة للمجسم دون أي حمل إضافي على المعالج الرسومي، شاملة منطقة التقاء التابلوه بحوض المحرك مع إزالة الزوائد الجانبية، وقوائم الأبواب الداخلية، وبطانة السقف، وتقفيل أسفل الهيكل.
- ترقية دقة معالجة خامات المقاعد إلى `1024x1024` مع تفعيل التنعيم الاتجاهي (`Anisotropic Filtering`).

#### 2. إعادة تصميم واجهة مشغل الصوتيات الرئيسي (Shine Wave Player)
- إعادة هيكلة البطاقة الرئيسية للمشغل عبر تكبير مساحة غلاف الألبوم والمجسم التفاعلي بشكل متناظر على الجانبين، وتوسيط عنوان المقطع أو المحطة بينهما، ونقل مؤشر الموجات الصوتية (`Equalizer`) إلى الأسفل مع دعم التمرير المباشر منه وإزالة شريط التمرير المكرر.
- معايرة أبعاد النافذة الرئيسية وأشرطة التبويبات وأزرار التحكم لتتوافق بالكامل مع أبعاد شاشة السيارة الفعلية (`960x1080`) دون أي اقتصاص أفقي أو رأسي في الواجهتين العربية والإنجليزية.

#### 3. تخصيص عناصر التحكم حسب المصدر ومزامنة البلوتوث
- قصر أزرار أوضاع التشغيل (`التكرار`، `التشغيل العشوائي`، `قائمة التشغيل`) وميزة السحب للتقديم والتأخير والضغط المطول (`±10 ثوانٍ`) من الشاشة أو أزرار المقود على المصادر الداعمة لها فقط (`الفلاشة والملفات المحلية` و`تطبيقات الميديا`)، وإخفاؤها تلقائياً في أوضاع `البلوتوث` و`راديو السيارة` و`راديو الإنترنت`.
- تفعيل عرض التوقيت الفعلي والمدة الزمنية ومؤشر موضع التشغيل اللحظي على كل من الشريط المموج في المشغل المصغر ومؤشر `Equalizer` في المشغل الرئيسي أثناء الاستماع عبر البلوتوث، مع تحسين دقة مزامنة بيانات `AVRCP` و`MediaSession`.

#### 4. استقرار وتشغيل راديو السيارة (FM / AM)
- معالجة تعارض توجيه الصوت مع خدمة النظام عبر توحيد إدارة مسار صوت الراديو (`STREAM_RADIO`) من خلال جسر السياسة الصوتية الموحد دون التأثير على سلاسة التنقل بين المصادر.
- تصحيح مطابقة نطاقات التردد (`FM` و`AM`) عند قراءة المحطات المخزنة في قاعدة بيانات النظام الأصلية، وإضافة ذاكرة تخزين دائمة للمحطات والتردد الأخير لكل نطاق، وضبط خطوة التردد القياسية لنطاق `AM` (`9 kHz`)، وتحسين آلية البحث التلقائي وحفظ المحطات مع تحديث الواجهة لحظياً.

---

### Second: English

#### 1. 3D Vehicle Model and Interior Cabin Refinements
- Unified semi-transparent glass rendering across all four door windows and rear quarter windows from both interior and exterior camera perspectives.
- Sealed structural cabin and chassis gaps by welding supplementary geometry directly into static meshes with zero additional draw-call overhead, including the dashboard-to-cowl firewall junction (with protruding lateral edges trimmed), door jambs, interior headliner, and underbody shield.
- Upgraded the dynamic seat texture pipeline to `1024x1024` with anisotropic filtering.

#### 2. Shine Wave Player Main Studio Redesign
- Restructured the primary player header with symmetrical enlarged album artwork and interactive 3D mascot frames, centered track and station metadata between them, relocated the live waveform equalizer directly underneath with integrated scrubbing support, and removed the redundant secondary seek bar.
- Calibrated panel dimensions, source navigation tabs, and transport controls to fit natively within the `960x1080` head-unit viewport without horizontal or vertical clipping in both RTL (Arabic) and LTR (English) layouts.

#### 3. Source-Specific Transport Capabilities and Bluetooth Telemetry
- Restricted `Repeat`, `Shuffle`, `Queue`, interactive waveform scrubbing, and `±10s` long-press/steering-wheel fast-seek strictly to supported sources (`USB & Local Files` and `Media Applications`), automatically hiding unsupported controls on `Bluetooth`, `Car Radio`, and `Internet Radio`.
- Enabled real-time elapsed/duration timestamps and live playback progress indicators on both the home mini-player waveform and the Studio equalizer during Bluetooth audio streaming, backed by `AVRCP` and `MediaSession` position interpolation.

#### 4. Car Radio (FM / AM) Tuner and Audio Routing Fixes
- Resolved OEM `AudioPolicyManager` singleton contention by routing `STREAM_RADIO` consistently through the unified `QingganAudioPolicyBridge` while preserving existing source-switching behavior.
- Fixed `FM`/`AM` band identifier mapping when importing stations from the OEM radio provider, added persistent per-band frequency memory and station caching, enforced standard `9 kHz` AM channel stepping, and improved automatic station scanning with real-time UI synchronization.

---

## v2.1.5 – 2026-11-24

### 🇸🇦 العربية
- ⚡ **قفزة ضخمة في أداء وسلاسة مجسم الـ 3D**:
  - رفع معدل الإطارات من 12 FPS إلى 45-50 FPS عبر بنية خامات Lambert المحسنة وتوليد خريطة انعكاسات استوديو بيئية فائقة الخفة بدون إجهاد المعالج الرسومي Adreno 506.
  - إزالة التهنيج وتقطيع اللمس في OrbitControls بدعم حركة ناعمة ومستقلة عن الفريمات.
- 🎨 **تحسينات بصرية واقعية وتفاصيل المجسم**:
  - تقفيل فجوة التابلوه مع الزجاج الأمامي ودمج جسر ديكور أصلي متناسق مع مقصورة السيارة.
  - ضبط تظليل الزجاج الأمامي وإضاءة مقصورة الصالون وفرش المقاعد بدرجات ألوان واقعية ومتوازنة.
- 🛡️ **منظومة أمان فتح الشنطة**:
  - منع استجابة فتح الشنطة على المجسم ثلاثي الأبعاد أثناء حركة السيارة مع إشعار صوتي/تنبيهي مطابق للواقع.

---

### 🇬🇧 English
- ⚡ **Huge 3D Cockpit Performance & Smoothness Boost**:
  - Boosted framerate from ~12 FPS to 45–50 FPS by migrating to lightweight Lambert material shaders with an optimized procedural studio environment map, eliminating GPU bottlenecks on Adreno 506.
  - Eliminated touch lag and stutter in OrbitControls with frame-rate independent damping and touch listener deduplication.
- 🎨 **Visual Refinements & Model Polish**:
  - Sealed dashboard-to-windshield gap with a native molded bridge matching the real car interior cabin.
  - Balanced windshield frit band shading, interior cabin lighting, and leather seat tones for realistic ambiance.
- 🛡️ **Trunk Safety Interlock**:
  - Prevented trunk toggle on the 3D model while vehicle is in motion, synced with real car safety logic and audio warning chime.

---

## v2.1.4 – 2026-11-24
- تحسينات في مشغل الموسيقى (إضافة تحكم كامل من الطارة، تحسين استجابة الأزرار، ودعم جميع مصادر الصوت).
- تحسينات في آلية عمل المجسم الـ3D (تحسين أداء التحميل والعرض، تقليل التأخير، وتحديث الإضاءة).
