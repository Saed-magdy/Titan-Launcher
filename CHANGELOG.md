# Titan Cockpit Launcher - Changelog

## Release v3.0.1-dev — 2026-12-07

### العربية (Arabic)
- **تمرير وتقديم/ترجيع صوتيات البلوتوث (نسخة تجريبية للمراجعة على فرع dev):**
  - فحص تلقائي لقدرات الهاتف المتصل بالبلوتوث لتشغيل السحب المباشر على شريط التقدم عند دعم الهاتف له، وتحويله لعرض حي دون سحب وهمي عند عدم الدعم.
  - دعم **الضغط المطوّل على أزرار السابق/التالي وأزرار الدركسيون** للتقديم والترجيع السريع في تبويب البلوتوث والبطاقة المصغّرة عبر أوامر AVRCP القياسية.
  - توحيد مسار إرسال أمر **المقطع التالي/السابق** في البلوتوث لمنع تداخل الأوامر وتحسين استجابة الهواتف (خصوصًا Samsung) لتبديل المقاطع بدل التقديم بالخطأ.

### English
- **Bluetooth Seek & Fast-Forward / Rewind (dev test build):**
  - Dynamically checks connected phone capabilities so progress-bar scrubbing works whenever supported, switching cleanly to a read-only progress bar when unsupported.
  - Added **long-press Fast-Forward / Rewind** on studio, mini-card, and steering-wheel Prev/Next controls in Bluetooth mode using standard AVRCP hold commands.
  - Unified Bluetooth **Next / Previous** skip dispatch into a single-path fallback to eliminate command collisions and ensure consistent track skipping across Samsung and Android phones.

## Release v3.0.0 — 2026-12-07

### العربية (Arabic)

#### 1. تصميم عصري جديد بالكامل (Windows 11)
##### المظهر والألوان
- إعادة تصميم جميع القوائم والنوافذ بأسلوب عصري واضح مع الحفاظ على الخطوط العربية والإنجليزية المريحة للعين.
- دعم الأوضاع **الفاتح والداكن والتلقائي** (يتبدل تلقائيًا مع تشغيل وإطفاء أنوار السيارة).
- باليتة ألوان موحّدة من **10 ألوان** (6 ألوان باستيل هادئة + 4 ألوان حيوية: **الأزرق السيان، اللبني، الأصفر الجولد، والبرتقالي**) تُطبَّق على لون التمييز وخلفية السيارة 3D وخلفية صفحات الويدجت، مع تحديد دائري أنيق حول اللون المختار.

##### الإعدادات والتنظيم
- تقسيم الإعدادات إلى **5 أقسام جانبية منظّمة** ببطاقات قابلة للطي تعرض ملخص الإعدادات الحالية وتُحفظ تلقائيًا دون الحاجة للتأكيد المتكرر.
- إغلاق سلس لجميع النوافذ بالضغط خارجها، مع إتاحة إعادة اختيار مدينة الطقس بسهولة من إعدادات الشاشة الرئيسية.

#### 2. صفحات الويدجت والاختصارات
##### مساحة عمل متعددة الصفحات
- إمكانية إضافة حتى **صفحتين إضافيتين** بجانب شاشة السيارة ثلاثية الأبعاد لإضافة الويدجت واختصارات التطبيقات والمجلدات، مع شريط سفلي للتنقل وتعيين الصفحة الافتراضية، وخيار **قفل التعديل** أثناء القيادة.

##### ويدجت Titan المدمجة وإدارة التطبيقات
- إطلاق **6 ويدجت مدمجة** متصلة ببيانات السيارة مباشرة: الوقود والمدى، ملخص الرحلة، صحة السيارة والإطارات، التحكم السريع والرام، الساعة والطقس، ومشغّل الموسيقى المصغّر.
- قائمة خيارات سريعة بالضغط المطوّل على أي تطبيق أو مجلد (فتح، معلومات، إيقاف، إعادة تسمية، إزالة، أو إلغاء التثبيت)، مع تحديث فوري عند تثبيت أو حذف أي تطبيق.

#### 3. تطوير شامل لمشغّل الصوتيات (Shine Wave)
##### البلوتوث وتطبيقات الميديا
- عرض دقيق لاسم الهاتف المتصل فعليًا بالصوت، مع دوران سلس ومستقر لغلاف الألبوم دون تقطيع.
- فتح **قائمة التشغيل** تلقائيًا عند الدخول لتطبيقات الميديا، وتكبير صورة الألبوم بحيث يفتح الضغط عليها التطبيق المشغِّل مباشرة.

##### راديو الإنترنت، راديو السيارة، والفلاشة (USB)
- **إعادة اتصال تلقائية لراديو الإنترنت** عند فشل الاتصال الأولي أو انقطاع الشبكة أثناء القيادة.
- **تشغيل تلقائي فوري** عند اختيار أي مقطع أو تبديل المصدر، وانتقال تلقائي متواصل بين مجلدات فلاشة USB.
- تنسيق متوازن لأشرطة الـ Equalizer عبر جميع مصادر الصوت وحل مشكلة التوقف المفاجئ بعد التشغيل.

#### 4. السلامة، تنبيهات السائق، والطقس
##### تنبيهات الوقود والإطارات والسرعة
- بانرات تنبيه جديدة تظهر أعلى الشاشة بحجم مستطيل أنيق ومناسب للنص (داخل اللانشر وفوق التطبيقات الأخرى مثل الخرائط) مع أزرار سريعة (موافق، البحث عن محطة، كتم للرحلة، أو فتح شاشة الإطارات).
- رسم توضيحي في تنبيه **ضغط الإطارات** يحدد الإطار المتأثر باللون الأحمر، وتطوير **تنبيه السرعة** (حد ثابت أو السرعة القانونية عبر Radarbot مع تنبيه صوتي وتهدئة صوت الموسيقى)، ومنع فتح الشنطة إلا عند التوقف التام.

##### كمبيوتر الرحلة والطقس
- إضافة **متوسط السرعة وأقصى سرعة** وخيار التصفير التلقائي للرحلة A بعد التوقف لأكثر من ساعتين.
- الاحتفاظ بآخر قراءة للطقس عند انقطاع الإنترنت، وعرض نافذة **توقعات الطقس اليومية** عند الضغط عليه في الشريط العلوي.

#### 5. الأداء والاستقرار
##### سرعة الاستجابة وأولوية الكاميرا
- منح **أولوية كاملة لكاميرا 360°** لضمان عرض فوري وسلس دون أي بطء، مع حماية أزرار الدركسيون من التعارض أثناء المكالمات والكاميرا.
- تحسين شامل لإدارة الذاكرة وتخفيف استهلاك المعالج لتسريع الإقلاع وضمان استقرار اللانشر في الرحلات الطويلة.

##### الرام والنسخ الاحتياطي
- تطوير **تنظيف الذاكرة (RAM)** مع عرض المساحة المحرّرة وقائمة استثناءات للتطبيقات المهمة.
- توسيع **النسخ الاحتياطي والاستعادة** ليشمل صفحات الويدجت، المحطات المفضلة، واستثناءات الرام، مع عرض تفاصيل التحديث ونسبة التحميل داخل التطبيق.

---

### English

#### 1. All-New Modern Design (Windows 11 Style)
##### Themes & Colors
- Redesigned all menus and popups with a clean modern look while keeping crisp Arabic and English typography.
- Added **Light, Dark, and Auto** modes synced automatically with the car's headlights.
- Unified **10-color palette** (6 refined pastels + 4 vivid colors: **Cyan Blue, Sky Blue, Golden Yellow, and Vibrant Orange**) applied across Accent Color, 3D Car Background, and Widget Pages, with a clean circular selection ring.

##### Settings & Usability
- Organized Settings into **5 clear sidebar sections** with collapsible cards, live summaries, and automatic saving.
- Smooth outside-tap dismissal for all popups, and easy Weather city re-selection right from Main Screen settings.

#### 2. Widget Pages & Shortcuts
##### Multi-Page Workspace
- Add up to **2 extra swipeable Widget Pages** alongside the 3D Car screen for widgets, app shortcuts, and folders, with a bottom page bar (switch, set default page, add/delete) and an optional **Lock Layout** switch.

##### Built-in Titan Widgets & App Menu
- Added **6 live-synced built-in widgets**: Fuel & Range, Trip Summary, Vehicle Health & TPMS, Quick Controls & RAM, Clock & Weather, and Mini Music Player.
- Added a **long-press menu** for apps and folders (Open, Info, Force Stop, Rename, Remove, or Uninstall) with automatic list updates when apps are installed or removed.

#### 3. Shine Wave Audio & Media Upgrade
##### Bluetooth & Media Apps
- Accurate display of the actively connected audio phone and silky-smooth, uninterrupted album cover rotation.
- **Active Queue** now opens and loads automatically in Media Apps, with a larger album cover that opens the source app on tap.

##### Internet Radio, Car Radio & USB
- **Automatic reconnection for Internet Radio** if the initial connection fails or the network drops while driving.
- **Instant auto-play** on track or source selection, continuous cross-folder USB playback, balanced Equalizer bar spacing across all sources, and improved playback stability.

#### 4. Safety Alerts, Trip Computer & Weather
##### Fuel, Tyre Pressure & Speed Alerts
- Compact, rectangular top-of-screen alert banners (both inside the launcher and over apps like Maps) with quick actions (OK, Find Station, Mute for Trip, or Open TPMS).
- Visual **tyre pressure diagram** highlighting the affected wheel in red, upgraded **Speed Alert** (Fixed Limit or Road Limit via Radarbot with voice ducking), and a standstill-only trunk safety lock.

##### Trip Computer & Weather
- Added **average & maximum speed** plus optional automatic Trip A reset after 2+ hours parked.
- Preserved offline weather readings and added a tap-to-open **daily forecast** window from the top status bar.

#### 5. Performance & Reliability
##### Responsiveness & 360° Camera Priority
- Full priority for the **360° surround camera** for instant, smooth display, plus steering-wheel button protection during calls and camera use.
- Major memory and speed optimizations for faster startup and rock-solid stability on long drives.

##### RAM Cleanup & Backup
- Enhanced **RAM cleaner** with freed-memory details and an app exclusions list.
- Expanded **Backup & Restore** to include widget pages, radio favorites, and RAM exclusions, plus clearer in-app update progress.

---

## Release v2.4.0 — 2026-12-05

### العربية (Arabic)

#### واجهة Windows 11 Fluent — التحديثات الجديدة
- **بلور خلفية Shine Wave Player:** تفعيل البلور (backdrop-filter blur 14px + saturate 125%) على استوديو Shine Wave مع تعتيم 48%، وبانل يفضل معتم (#202020) وحاد، مع fallback للـ WebView القديم (blur عبر CSS filter). Quick Picker لم يتغير.
- **أكورديون الإعدادات:** الكروت اللي فيها خيارات إضافية (3D Background, Widget Pages Background, Weather, Low Fuel, Tyre, Speed) تصير أكورديون مقفول افتراضيًا، مع حفظ الحالة في localStorage والـ chevron، و master-switch بيخفي الـ chevron ويقفل الكرت.

#### واجهة السرعة والتحذيرات
- **Toast السرعة:** سطح Win11 جديد (سطح الكرت #2B2B2B، شريط الخطر 4px، radius 8dp) بدل البرتقالي، بزاوية 200ms، وبلا glow.
- **بانر السلامة فوق التطبيقات:** نظام overlay جديد (SafetyOverlayView) على شكل banner زاوية علوي 90%، radius 8dp، أزرار صريحة (OK / Find station / Mute trip / TPMS Screen)، auto-dismiss (12s للسرعة / 20s للوقود والإطار)، وكل الأزرار إجراءية. الأولوية: وقود/إطار فوق سرعة.

#### واجهة
- **شريط الإعدادات:** اتجه من 224px لـ 200px، مع الحفاظ على حجم الخط ولمسات اللمس الآمنة.
- **إزالة X:** اتخلى كل النوافذ عن زر X، والإغلاق بالضغط خارج النافذة أو عن عنوان App Drawer أو الـ backdrop (Restore).

#### تحسينات UI/UX النهائية
- **ملخصات الأكورديون:** رأس كل كرت إعدادات يعرض القيمة الحالية (الوضع، المدينة، مستويات الوقود، حد السرعة) في وضع الطي، وتختفي عند الفتح.
- **المؤشرات:** شريط أكسنت 3px على تبويب الإعدادات النشط، وحدود كروت أوضح في الثيم الفاتح، وخيارات السيارة 3D مجمعة في كرت واحد بفواصل.
- **الحفظ التلقائي:** أي تغيير في الإعدادات يُحفظ بعد 0.6 ثانية مع إشعار صغير «تم الحفظ تلقائياً»، مع بقاء زر Save Settings للحفظ الصريح. لا تُرسل أوامر CAN للسيارة أثناء الحفظ التلقائي، والحفظ الصريح لا يغيّر إعداد القفل إلا إذا كانت أداة التحكم معروضة، حتى لا يطغى خيار مخفي على إعداد السيارة الأصلي.
- **بانرات السلامة:** مسافات 8dp بين الأزرار، إجراء أساسي واحد بالأكسنت، زر السرعة محايد «OK»، وشريط تقدم سفلي للاختفاء التلقائي.
- **إذن الظهور فوق التطبيقات:** بطاقة مترجمة بالكامل وتنبيه مرة واحدة عند أول تفعيل لتنبيهات الوقود/الإطار/السرعة.
- **الحركة:** توست السرعة أخف وبدون توهج، أنيميشن TPMS أصبح تلاشي/تكبير Fluent 200ms، وتوثيق استثناء مقياس استوديو Shine Wave مع fallback للبلور على الأجهزة الضعيفة.

### English

#### Windows 11 Fluent — v2.4.0 changes
- **Shine Wave blur:** re-enabled backdrop-filter blur(14px) + saturate(125%) with a 48% scrim on the studio overlay, sharp dark panel (#202020), plus CSS-filter fallback for older WebViews. Quick Picker untouched.
- **Settings accordion:** cards with extra options (3D Background, Widget Pages Background, Weather, Low Fuel, Tyre, Speed) are now collapsible by default, persisted in localStorage with a chevron; master switches hide the chevron and force collapse.
- **Default Startup Page split:** the combined card was split into two cards (Default Startup Page / Lock Widget Pages Layout).

#### Speed & alerts
- **Speed toast:** new Win11 toast surface (card #2B2B2B, 4px danger bar, 8dp radius) replacing the orange style, with a 200ms slide and no glow.
- **Safety overlay over other apps:** new native banner (90% width top, 8dp radius, explicit actions OK / Find station / Mute trip / TPMS Screen, auto-dismiss 12s speed / 20s fuel-tyre), fuel/tyre priority over speed.

#### UI
- **Settings rail:** narrowed from 224px to 200px while keeping the same font size and safe touch targets.
- **Close buttons:** all X marks removed; close via outside click, drawer title, or backdrop (restore modal).

#### Final UI/UX refinements
- **Accordion summaries:** each settings card header shows the current value (mode, city, fuel levels, speed limit) while collapsed, and hides it when expanded.
- **Details:** a 3px accent indicator on the active settings tab, clearer card borders in the light theme, and the Vehicle 3D options grouped into one card with dividers.
- **Auto-save:** every settings change is saved after 0.6s with a small "Saved automatically" toast, while the explicit Save Settings button remains. Auto-save never sends CAN commands to the car, and an explicit Save only syncs a lock setting when its control is visible, so a hidden control cannot overwrite the car's own lock configuration.
- **Safety banners:** 8dp button spacing, one primary accent action, a neutral "OK" speed action, and a bottom progress bar for auto-dismiss.
- **Overlay permission:** fully translated card plus a one-time hint when fuel/tyre/speed alerts are first enabled.
- **Motion:** lighter speed toast without glow, Fluent 200ms TPMS fade/scale, and a documented Shine Wave studio scale exception with a low-GPU blur fallback.

#### Release
- Version 2.4.0 (versionCode 17); safety alerts over other apps now use a native Fluent overlay window with a manual overlay permission flow.

## Release v2.3.0 — 2026-12-05

### العربية (Arabic)

#### واجهة Windows 11 Fluent — المراحل الأربع
- **المرحلة 1 — الأساسات والديالوجات:** توكنز Fluent محدّثة، سطح ديالوج/فلاي أوت منفصل (#2B2B2B غامق / #F5F5F5–#F9F9F9 فاتح)، راديوس 8dp للديالوج و4dp للكروت والأزرار، سكريم واحد 30% بدل التعتيم المزدوج، وحركة فتح 200ms (تلاشي + تكبير 0.96→1.0) وإغلاق 150ms.
- **المرحلة 2 — القوائم والفلاي أوت:** قائمة سياق التطبيقات وقوائم الصفحات والمجلدات ومُنتقيات التطبيقات/الويدجتات على نفس السطح والراديوس، مع الحفاظ على أحجام اللمس الآمنة (صفوف 52dp و22sp). قائمة السياق تفتح في 300ms وتغلق في 220ms.
- **المرحلة 3 — عناصر التحكم:** أزرار أساسية/ثانوية/خطر موحّدة، حقل نص براديوس 4dp وخط أكسنت 2dp عند التركيز، وسلايدر Settings بطبقتين (حلقة بيضاء 20dp + نقطة أكسنت 10dp). سلايدر Quick Settings يبقى صلبة 9dp كما في المرجع.
- **المرحلة 4 — WebView ومؤشر الصفحات:** تحديث توكنز CSS (الأكسنت الغامق #4CC2FF، سطح الفلاي أوت، الراديوس، السكريم 30%، التوجل 40×20، حركة الديالوج 200ms)، وتحويل نقطة الصفحة النشطة إلى كبسولة 20×8dp مع الحفاظ على مناطق اللمس.

#### تصحيحات القياس الخمسة
- الأكسنت الغامق #4CC2FF بدل #60CDFF، سطح فلاي أوت/ديالوج مستقل، سكريم 30% مفرد، أزمنة 300/220/200/200ms، وسلايدر Settings بطبقتين.

### English

#### Windows 11 Fluent UI — Four Phases
- **Phase 1 — Tokens & dialogs:** updated Fluent tokens, a separate dialog/flyout surface (#2B2B2B dark / #F5F5F5–#F9F9F9 light), 8dp dialog and 4dp card/button radii, a single 30% scrim instead of double dimming, 200ms open (fade + 0.96→1.0 scale) and 150ms close.
- **Phase 2 — Menus & flyouts:** app context menu, page/folder menus, and app/widget pickers now share the same surface and radii while keeping safe in-car touch sizes (52dp rows, 22sp). The context menu opens in 300ms and closes in 220ms.
- **Phase 3 — Controls:** unified primary/secondary/danger buttons, a 4dp text field with a 2dp accent focus underline, and a two-layer Settings slider (20dp white ring + 10dp accent dot). The Quick Settings slider stays solid 9dp as measured.
- **Phase 4 — WebView & page indicator:** CSS tokens updated (dark accent #4CC2FF, flyout surface, radii, 30% scrim, 40×20 toggle, 200ms dialog motion) and the active page dot is now a 20×8dp pill with the existing touch hit boxes preserved.

#### Five measurement corrections
- Dark accent #4CC2FF instead of #60CDFF, a dedicated flyout/dialog surface, a single 30% scrim, 300/220/200/200ms timings, and the two-layer Settings slider.

## Release v2.2.1 — 2026-12-03

### العربية (Arabic)

#### إصلاحات مشغّل ShineWave
- **إصلاح توقف مشغّل ShineWave عن العمل بعد التحديث:** كان المحرك يفشل في البدء عند إعادة تشغيل التطبيق إذا كان المصدر المحفوظ هو البلوتوث، مما يجعل زر التشغيل لا يستجيب. تم إصلاح ترتيب التهيئة.
- **زر التشغيل يعمل الآن بشكل حاسم:** الضغط على زر التشغيل/الإيقاف يرسل أمراً صريحاً (تشغيل أو إيقاف) حسب الحالة الظاهرة بدلاً من أمر تبديل أعمى قد يوقف الموسيقى بالخطأ.
- **مزامنة فورية للحالة:** يتم تحديث بطاقة ShineWave وحالة المحرك عند بدء التشغيل وبعد كل أمر وعند العودة للتطبيق، لمنع تعارض الواجهة مع المحرك.
- **إصلاح إيقاف التشغيل الذاتي:** كان نظام الصوت في السيارة يرسل إشارة فقدان تركيز صوتي مباشرة بعد بدء التشغيل، فيقوم المشغّل بإيقاف نفسه. تم تجاهل هذه الإشارة خلال أول ثانيتين من أمر التشغيل.
- **توجيه الصوت للموسيقى تلقائياً** عند تشغيل الفلاشة أو راديو الإنترنت، مع إعادة تفعيل مصدر الفلاشة تلقائياً إذا كانت قائمة التشغيل فارغة.

#### صفحات الودجت والثيم التلقائي
- **ثيم تلقائي أدق:** يتحول الوضع التلقائي إلى الداكن عند تشغيل أنوار اللوحة/الوقوف أو الأنوار المنخفضة أو العالية، ويعود إلى الفاتح عند إطفائها، مع احترام اختيار الفاتح/الداكن اليدوي.
- **تحسينات صفحة الودجت:** إزالة خانة "الأبواب" من ودجت صحة السيارة، وتكبير مقياس المحتوى، وتحسين إعادة ترتيب العناصر ومزامنة مؤشر الصفحات.

#### قائمة سياق للتطبيقات (بنمط SystemUI)
- **قائمة جديدة بالضغط المطول** على اختصارات التطبيقات في صفحات الودجت وداخل المجلدات، بنفس بطاقة SystemUI العائمة (حواف دائرية، تقسيم واضح، وأحجام نصوص مطابقة).
- **الخيارات:** فتح التطبيق، معلومات التطبيق، إيقاف إجباري، إعادة التسمية، إزالة من الصفحة/المجلد، وإلغاء التثبيت للتطبيقات غير النظامية فقط.
- **بدون خيار Set as Default Launcher** لأنه خاص بدرج تطبيقات SystemUI وليس بصفحات Titan.
- **الحفاظ على السحب والإفلات:** القائمة تظهر فقط عند الضغط المطول بدون سحب، ويظل سحب الاختصارات وترتيبها يعمل كما هو.
- **احترام قفل التعديل:** تظل خيارات الفتح والمعلومات والإيقاف متاحة، وتُخفى خيارات إعادة التسمية والإزالة عند قفل صفحات الودجت.

### English

#### ShineWave Player Fixes
- **Fixed ShineWave failing to start after an update:** the engine could crash during initialization when the saved source was Bluetooth, leaving the play button dead. Initialization order is now correct.
- **Deterministic play/pause intent:** the play button now sends an explicit `play` or `pause` command based on the visible state instead of a blind `toggle` that could pause playback by mistake.
- **Forced state resync:** the ShineWave card and engine state now resync on startup, after every transport command, and when the app regains focus.
- **Fixed self-pausing playback:** the factory audio policy emits a spurious `AUDIOFOCUS_LOSS` right after playback starts; the player now ignores it during a short grace window after a play request.
- **Audio route and empty-queue fallback:** starting local or internet playback now routes audio to the music stream, and an empty queue re-activates the local source automatically.

#### Widget Pages & Auto Theme
- **More accurate auto theme:** Auto now switches to Dark when the position/dashboard lights, low beam, or high beam are on, and back to Light when all are off, while still respecting manual Light/Dark.
- **Widget page polish:** removed the unused "Doors" cell from the Vehicle Health widget, increased the content scale, improved item relayout, and synced the page indicator.

#### App Context Menu (SystemUI-style)
- **New long-press menu** for app shortcuts on widget pages and inside folders, using the same floating SystemUI card style (rounded corners, clear divider, matching text sizes).
- **Actions:** Open, App Info, Force Stop, Rename, Remove from page/folder, and Uninstall for non-system apps only.
- **No "Set as Default Launcher"** because that action belongs to the SystemUI app drawer, not Titan widget pages.
- **Drag & drop preserved:** the menu appears only when a long-press ends without dragging, so shortcut dragging and reordering keep working.
- **Layout Lock respected:** Open, App Info, and Force Stop remain available, while Rename and Remove are hidden when widget-page editing is locked.

---

## Release v2.2.0 — 2026-12-02

### العربية (Arabic)

#### أبرز الميزات والتحديثات
- **تصميم Windows 11 الجديد بالكامل لكل القوائم والنوافذ (مع الحفاظ على خطوطنا الحالية):**
  - إعادة تصميم جميع قوائم الإعدادات والنوافذ المنبثقة (TPMS، كمبيوتر الرحلة، الطقس، التنبيهات، درج التطبيقات، استثناءات الرام، التحديثات، فتحة السقف، والنسخ الاحتياطي) بأسلوب Windows 11 الحديث والواضح مع الحفاظ الكامل على خطوطنا العربية والإنجليزية الأصلية.
  - **تقسيم الإعدادات إلى 5 خانات جانبية منظّمة** بدلاً من تكدّس العناصر:
    1. **السيارة 3D** (الألوان، السقف، المقاعد، الصادم، اللوحة)
    2. **المظهر والصفحات** (الثيم الفاتح/الداكن/التلقائي، لون التمييز، اللغة والأرقام، الصفحة الافتراضية، قفل تعديل الصفحات، الطقس)
    3. **التنبيهات والقيادة** (الوقود، ضغط الإطارات TPMS، تنبيه السرعة)
    4. **النظام والأداء** (التوقيت بدون إنترنت، استثناءات الرام، التشغيل التلقائي، الحماية، اللانشر الافتراضي)
    5. **التحديثات والدعم** (فحص التحديثات، النسخ الاحتياطي الشامل، الإبلاغ عن المشاكل والتقارير)
  - **وضع فاتح وداكن وتلقائي (Light / Dark / Auto):** إمكانية التبديل اليدوي أو التبديل التلقائي مع تشغيل وإطفاء أنوار السيارة (الليل والنهار).
  - **اختيار لون التمييز (Accent Color):** 6 ألوان تمييز قابلة للاختيار تُطبّق فوراً على الأزرار النشطة ومفاتيح التشغيل والمؤشرات في كل القوائم والـ Widgets.
- **صفحات الـ Widgets القابلة للسحب + الشريط السفلي الأبيض الموحّد:**
  - إمكانية إضافة حتى **صفحتين إضافيتين للـ Widgets** بجانب شاشة السيارة ثلاثية الأبعاد (إجمالي 3 صفحات) تدعم ويدجت أندرويد واختصارات التطبيقات والمجلدات.
  - **شريط مؤشر صفحات أبيض واضح** فوق شريط التكييف مباشرة في جميع الصفحات (بما فيها شاشة الـ 3D)، يتيح مباشرة: التنقل بين الصفحات، **تعيين أي صفحة كصفحة افتراضية (Default Page)** وحفظها دائماً، **إضافة صفحة جديدة (`+`)** حتى صفحتين، و**حذف الصفحة الحالية** مع رسالة تأكيد (مع حماية كاملة تمنع حذف صفحة الـ 3D).
  - **قفل تعديل الصفحات (Lock Layout):** خيار اختياري في الإعدادات لمنع تحريك أو حذف العناصر بالخطأ أثناء القيادة.
  - **تحسينات السحب والنسخ الاحتياطي والترجمة:** منع تعارض السحب مع النوافذ المنبثقة ومشغّل الصوت، ربط زري Home وBack بالصفحات، دعم كامل للعربية والإنجليزية والروسية، وتضمين صفحات الـ Widgets والمجلدات داخل النسخ الاحتياطي والاستعادة.
- **6 ويدجت مدمجة جاهزة من Titan (Titan Built-in Widgets):**
  - **الوقود والمدى (2×2)**، **ملخص كمبيوتر الرحلة A/B (4×2)**، **صحة السيارة وTPMS (4×2)**، **التحكم السريع والرام (4×1)**، **الساعة والطقس (4×2)**، و**مشغّل Shine Wave المصغّر (4×2)** — جميعها متصلة ببيانات السيارة الحية وتدعم الوضع الفاتح والداكن ولون التمييز.

---

### English

#### Highlights & New Features
- **Complete Windows 11 Fluent Redesign Across All Menus & Popups (Preserving Original Fonts):**
  - Redesigned Settings and all launcher popups (TPMS, Trip Computer, Weather, Alerts, App Drawer, RAM Exclusions, Updater, Sunroof, Backup/Restore, and Diagnostics) in a clean Windows 11 style while preserving our existing Arabic and English typography.
  - **Reorganized Settings into 5 Clean Sidebar Sections:** `Vehicle 3D`, `Appearance & Pages`, `Safety & Alerts`, `System & RAM`, and `Updates & Backup`.
  - **Light / Dark / Auto Theme Modes:** Switch manually between Light and Dark, or enable **Auto** to follow the car's headlights (day/night).
  - **Selectable Accent Color:** 6 accent swatches applied immediately across active controls, toggle switches, indicators, native dialogs, and built-in widgets.
- **Swipeable Widget Pages + Unified White Bottom Page Bar:**
  - Add up to **2 extra Widget Pages** alongside the 3D Car screen (3 pages max) supporting Android AppWidgets, large app shortcuts, and folders.
  - **Crisp White Bottom Page Bar** directly above the Climate Bar on all pages (including 3D): jump between pages, set **any page as the persistent Default Page**, add a new page (`+`, up to 2 extra), or delete the current widget page with confirmation (3D screen is permanently protected from deletion).
  - **Optional Lock Layout Toggle:** Lock dragging/editing on widget pages from Settings to prevent accidental changes while driving.
  - **Polish & Integration:** Modal/seekbar swipe protection, Home & Back button page navigation, full AR/EN/RU localization with RTL, and Widget Pages included in Backup & Restore.
- **6 Built-in Titan Widgets:**
  - **Fuel & Range (2×2)**, **Trip A/B Summary (4×2)**, **Vehicle Health & TPMS (4×2)**, **Quick Controls & RAM (4×1)**, **Clock & Weather (4×2)**, and **Mini Shine Wave Player (4×2)** — all live-synced with vehicle telemetry and Windows 11 Light/Dark/Accent themes.

---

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
