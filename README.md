# Titan Launcher — AR Edition

Official **release-only** repository for the AR edition of **Titan Launcher** (Titan Cockpit Launcher), the custom cockpit for Dongfeng Aeolus Shine / Qinggan Android head units.

> **Source code is not published in this repository.** This repository contains release notes and signed APK downloads only.

## Download

Get the latest APK from **[Releases](https://github.com/Saed-magdy/Titan-Launcher/releases/latest)**.

Current version: **v3.2.29** — `Titan_Launcher_AR_v3.2.29.apk`

## Titan Launcher — سجل التغييرات

## الإصدار 3.2.28 — 21 ديسمبر 2026

> [!CAUTION]
> **تنبيه التثبيت — يلزم تحديث الملفين معًا**
>
> يتكوّن هذا الإصدار من **ملفين يجب تثبيتهما معًا**:
> 1. **Titan_Launcher_AR_v3.2.28.apk** — تطبيق اللانشر (10.9 MB).
> 2. **Titan_Launcher_Service_Dashcam.apk** — خدمة كاميرا 360° والداش كام والرؤية الجانبية (260 KB).
>
> ثبّت الملفين، ثم أعد فتح اللانشر مرة واحدة. يتضمن هذا الإصدار تحديثًا مهمًا لخدمة الداش كام لتشغيل **كاميرا الرؤية الجانبية** إلى جانب تسجيل الداش كام 360°. لا تحتاج نسخة AR إلى اشتراك لتفعيل الخدمة.
>
> **Installation notice — two files required**
>
> This release consists of **two files that must both be installed**:
> 1. **Titan_Launcher_AR_v3.2.28.apk** — the launcher (10.9 MB).
> 2. **Titan_Launcher_Service_Dashcam.apk** — the 360° dashcam and blind spot camera service (260 KB).
>
> Install both files, then reopen the launcher once. This release updates the companion service to power the **Blind Spot Camera** alongside 360° dashcam recording. The AR edition requires no subscription to activate the service.

---

## العربية

### 1. كاميرا الرؤية الجانبية (Blind Spot Camera)
#### التشغيل التلقائي واليدوي أثناء القيادة
- عرض شريط كاميرا مباشر أعلى الشاشة تلقائيًا عند تشغيل إشارة الانعطاف (الإشارة اليمنى تعرض الكاميرا اليمنى، واليسرى تعرض اليسرى)، دون أن تظهر عند تشغيل إشارة الانتظار (الفلاشر)، وتُغلق فور إطفاء الإشارة.
- إمكانية فتح وإغلاق الكاميرا الجانبية يدويًا من أزرار عجلة القيادة.
- أولوية ذكية للنظام بحيث تتوقف تلقائيًا عند تشغيل كاميرا 360° الأصلية للسيارة أو إطفاء الشاشة، مع إمكانية إغلاقها فورًا بزر الرجوع.

#### خيارات العرض والتخصيص
- اختيار أسلوب العرض بين **عرض المرآة (Mirror View)** بزاوية جانبية واسعة مع شارة النقطة العمياء، أو **العرض ثلاثي الأبعاد (3D View)**.
- التحكم في **درجة تعتيم الخلفية** خلف شريط الكاميرا (خفيف / متوسط / قوي)، وخيار **عكس الصورة أفقيًا** لتبدو كالمرآة الحقيقية.
- إضافة زر **تحديث خدمة الداش كام** مباشرة من داخل إعدادات اللانشر عبر الإنترنت مع عرض حالة الخدمة وصلاحية الظهور فوق التطبيقات.

### 2. محرّك الصوت والتعلية الآمنة حتى 120% (Sound & Boost)
#### تحسين جودة الصوت (Titan Sound Master)
- دمج نظام متكامل لتحسين نقاء وقوة صوت السيارة من داخل اللانشر عبر قسم جديد مخصص باسم **الصوت والتعلية (Sound & Boost)** يستفيد مباشرة من معالج الصوت في السيارة مع حماية للسماعات.
- إضافة **4 أنماط صوتية جاهزة** للتبديل السريع حسب ذوقك: **Titan Max**، **Extreme**، **Club**، و**Vocal**.

#### التعلية الآمنة للصوت حتى 120%
- خيار مستقل لرفع الصوت فوق الحد الأقصى المعتاد (100%) بشكل تدريجي وآمن على **4 خطوات بنسبة 5% لكل خطوة** (105% / 110% / 115% / 120%) مع حد أمان مدمج لحماية سماعات السيارة.
- عند الوصول إلى 100% والضغط على رفع الصوت، يظهر تنبيه تأكيدي لطيف قبل تفعيل التعلية الإضافية، مع دعم كامل لأزرار رفع وخفض الصوت من عجلة القيادة وأزرار التحكم داخل الإعدادات.
- الحفاظ الكامل على وضوح **التوجيه الصوتي لخرائط الملاحة (GPS)** وعدم انخفاض مستوى الصوت الأساسي عند 100%، مع حفظ جميع إعدادات الصوت ضمن النسخة الاحتياطية.

### 3. باليتة الألوان الكاملة (Custom Color Picker)
#### حرية كاملة لاختيار الألوان
- إضافة زر الألوان المفتوحة (**+**) في نهاية صفوف اختيار الألوان لكل من **لون التمييز (Accent)**، **خلفية السيارة ثلاثية الأبعاد**، و**خلفية صفحات الويدجت**.
- أداة اختيار ألوان متكاملة تتيح انتقاء أي درجة لون بحرية مع **معاينة فورية**، عرض رمز اللون، وحفظ تلقائي لآخر **6 ألوان مخصصة** اخترتها لسهولة الرجوع إليها.
- تكيّف تلقائي لتباين النصوص والأزرار وتدرجات الخلفية (الداكنة والفاتحة) لتبقى الواجهة واضحة ومريحة للعين مع أي لون.

### 4. مراقبة الذاكرة والتنظيف التلقائي الذكي (RAM & ZRAM)
#### متابعة حية لأداء الشاشة
- إضافة بطاقة **حالة الذاكرة الحية** داخل قسم **النظام والأداء** لعرض نسبة استهلاك الذاكرة العشوائية (RAM) والذاكرة المضغوطة (ZRAM) بشريط متغيّر اللون (طبيعي، ثم أصفر عند 80%، ثم أحمر عند 90%) مع زر للتنظيف الفوري بضغطة واحدة.

#### التنظيف التلقائي الذكي
- إضافة خيار **التنظيف التلقائي الذكي للذاكرة** (مُغلق افتراضيًا للأمان) يعمل تلقائيًا عند وصول استهلاك الذاكرة للنسبة التي تحددها (**75%** أو **80%** أو **85%**) مع فترة تهدئة لمنع التكرار، وعرض نتيجة آخر عملية تنظيف.
- حماية كاملة للتطبيقات الأساسية أثناء التنظيف (مثل اللانشر، لوحة المفاتيح، الخرائط، المشغّلات الصوتية، وأي تطبيقات تضيفها لقائمة الاستثناءات).

### 5. تحسينات الواجهة والأيقونات والاستقرار
- استبدال الأيقونات القديمة بـ **أيقونات متجهة (Vector) عالية الوضوح** وموحّدة في قوائم إضافة الويدجت، شريط إدارة الصفحات، وويدجت Titan المدمجة.
- تنظيم قائمة الإعدادات لتشمل الأقسام الجديدة بوضوح وسلاسة، مع تضمين جميع الإعدادات الجديدة داخل نظام النسخ الاحتياطي والاستعادة.

### ملاحظات هامة عند التحديث والتثبيت
- **تحديث الملفين معًا:** يتضمن هذا الإصدار تحديثًا مهمًا لملف خدمة الداش كام (Titan_Launcher_Service_Dashcam.apk) لتشغيل **كاميرا الرؤية الجانبية** إلى جانب تسجيل الداش كام 360°؛ لذا يُرجى تثبيت/تحديث **ملف اللانشر وملف خدمة الداش كام معًا**.
- **لتفادي تعارض الصوت:** إذا كنت قد ثبّت سابقًا أي تطبيق خارجي منفصل لتحسين الصوت أو تعليته (مثل TitanAudioMaster أو Bass Boost)، يُنصح بحذفه بعد التحديث والاكتفاء بمحرّك **الصوت والتعلية** المدمج داخل اللانشر.

---

## English

### 1. Blind Spot Camera
#### Automatic & Manual Operation
- Automatically displays a live camera strip at the top of the screen when activating a turn signal (right signal shows the right camera; left signal shows the left camera). Hazard lights do not trigger it, and the strip closes immediately once the signal turns off.
- Quick manual toggle via steering-wheel buttons.
- Smart priority handling that yields automatically to the car's OEM 360° camera or screen-off state, and dismisses instantly with the Back button.

#### View & Display Customization
- Choose between **Mirror View** (wide side-camera mirror with Blind Spot badge) or **3D View** (classic rear + side 3D view).
- Adjustable **background dimming** behind the camera strip (Light / Medium / Strong) and an optional **Mirror Stream** horizontal flip.
- Added an in-app **Dashcam Service Update** button right inside Settings, along with live service status and overlay permission check.

### 2. Built-in Sound Master & Safe Volume Boost (up to 120%)
#### Titan Sound Master
- Integrated an all-in-one audio enhancement suite under the new **Sound & Boost** settings tab, utilizing the car's audio processing with built-in speaker protection.
- Includes **4 ready-to-use sound profiles**: **Titan Max**, **Extreme**, **Club**, and **Vocal**.

#### Safe Volume Boost (up to 120%)
- Independent toggle to boost volume gradually beyond 100% in **4 smooth 5% steps** (105% / 110% / 115% / 120%) with a built-in safety cap to protect the car speakers.
- Pressing Volume Up at 100% displays a quick safety confirmation before boosting, with full support for steering-wheel volume buttons and on-screen controls.
- Protects GPS navigation voice guidance clarity, preserves full baseline loudness at 100%, and saves all audio preferences in Settings Backup & Restore.

### 3. Full Custom Color Picker
#### Unlimited Color Customization
- Added a rainbow **+** custom color picker at the end of the color rows for **UI Accent Color**, **3D Car Background**, and **Widget Pages Background**.
- Interactive color picker with **live preview**, color code display, and automatic history of your **last 6 custom colors**.
- Automatic text/button contrast adjustment and smooth dark/light gradients for clear readability with any chosen color.

### 4. Live RAM & ZRAM Monitor + Smart Auto-Cleanup
#### Real-Time Memory Monitoring
- Added a **Live RAM & ZRAM Monitor** inside **System & RAM** with a color-coded usage bar (normal, yellow at 80%, red at 90%) and a 1-tap manual cleanup button.

#### Smart Auto-RAM Cleanup
- Added an optional **Smart Auto-Cleanup** toggle (off by default for safety) that cleans memory automatically at your chosen threshold (**75%**, **80%**, or **85%**) with a cooldown interval and last-cleanup status report.
- Automatically protects essential apps (launcher, keyboard, navigation, active music players, and your custom excluded apps).

### 5. UI, Vector Icons & Stability
- Upgraded icons across widget pickers, the page manager bar, and built-in Titan widgets to crisp, unified **vector icons**.
- Updated Settings navigation to organize the new sections cleanly, with full backup and restore support for all new preferences.

### Important Update & Installation Notes
- **Update Both APKs:** This release includes an updated companion service (Titan_Launcher_Service_Dashcam.apk) required for both **360° Dashcam** and **Blind Spot Camera** — please install/update **both** the Launcher APK and the Dashcam Service APK.
- **Avoid Audio Conflicts:** If you previously installed a standalone audio booster app (such as TitanAudioMaster or Bass Boost), please uninstall it and use the built-in **Sound & Boost** engine instead.

---

## الإصدار 3.2.23 — 16 ديسمبر 2026

---

## العربية

### 1. مظهر جديد ونظام ثيمات

- نظام ثيمات متكامل يغيّر شكل الحواف والأزرار والخطوط والألوان والخلفيات في جميع الشاشات، مع الحفاظ على وظائف النظام كما هي.
- ثيمان مدمجان: Win 11 Fluent وApex Carbon.
- استوديو الثيمات: إنشاء ثيم خاص، وتعديله، وحفظه، وتصديره، واستيراده، وإعادة ضبطه، أو حذفه.
- خطوط جديدة: Cairo وSpace Grotesk، بجانب الخط الافتراضي.
- خيار العرض الأوسط: الساعة أو عدّاد سرعة رقمي في منتصف الشريط العلوي، مع إخفاء شريط الإضاءات عند اختيار العدّاد.
- تحسين لوحة القيادة: نسبة الوقود واللترات، وحرارة الهواء الخارجي، ومؤشرات أوضح للبيانات الأساسية.

### 2. مكوّنات الشاشة الرئيسية

- إظهار أو إخفاء أقسام الشاشة الرئيسية: شريط الإضاءات، وبطاقة الموسيقى، وأزرار التحكم بالسيارة، وشريط التطبيقات السريعة.
- ترتيب المكوّنات مباشرة من شاشة السيارة عبر وضع التعديل.
- المكوّنات المتبقية تحافظ على حجمها وتتوسط المساحة الفارغة تلقائيًا.
- حفظ التخطيط واستعادته مع النسخ الاحتياطي.

### 3. Shine Dashcam — تسجيل الكاميرا 360°

- تكامل كامل مع خدمة Shine Dashcam لتسجيل مقاطع من كاميرا 360° على ذاكرة USB خارجية.
- تسجيل متواصل بنظام المقاطع، مع إعادة تدوير أقدم المقاطع عند انخفاض المساحة الحرة.
- أوضاع الكاميرا: أمامية فقط، وخلفية وأمامية، وشبكة أربع كاميرات، و360° علوي مع أمامية.
- اختيار زاوية العدسة ومدة المقطع.
- بدء التسجيل تلقائيًا عند إقلاع النظام أو تشغيل الشاشة عند توصيل ذاكرة USB.
- قفل المقاطع المهمة لمنع حذفها.
- متصفح تسجيلات مع تشغيل المقاطع.
- معرض Wi-Fi محلي لتصفح المقاطع وتنزيلها من الهاتف دون استهلاك بيانات الإنترنت.
- عرض مباشر عن بُعد عبر Tailscale، عند إعداده.

### 4. السلامة والملاحة

- تنبيه السرعة يدعم الحد القانوني للطريق عبر بيانات OpenStreetMap، مع قاعدة حدود سرعة مصرية تعمل دون إنترنت.
- استمرار خيار الحد الثابت، والتنبيه الصوتي، وخفض صوت الموسيقى أثناء التنبيه.
- التحكم في مستوى صوت الملاحة وخرائط Google تلقائيًا ليبقى واضحًا فوق صوت الموسيقى.
- تحسينات في تنبيهات الوقود والإطارات والسرعة ورسائلها.
- الحفاظ على قفل الشنطة أثناء الحركة، وتأكيد الضغط المطول لنوافذ السيارة أثناء القيادة.
- تحسين ظهور التنبيهات فوق التطبيقات الأخرى.

### 5. الحماية والاستقرار

- تعزيز حماية ملفات التطبيق ومنع التلاعب بها.
- تحسينات في الأداء والاستقرار وسرعة الإقلاع.
- الحفاظ على النسخ الاحتياطي والاستعادة لكل الإعدادات المدعومة.

### 6. ملاحظات التحديث

- يمكن التحديث مباشرة من الإصدارات السابقة.
- يُنصح بعمل نسخة احتياطية من الإعدادات قبل التحديث.
- يشمل هذا الإصدار أيضًا تحسينات الإصدار 3.1.0: تبديل مصادر الصوت من زر MODE، وتنبيهات السلامة المحسّنة، والنسخ الاحتياطي الكامل، وتحرير صفحات الويدجت، وحارس الوقت دون إنترنت، وSmart 360، وSmart Lock.
- متطلبات التشغيل: Android 8.1 أو أحدث، ومعمارية armv7، وشاشة عمودية 960×1080.
- هذا مشروع مستقل، غير تابع لشركة Dongfeng أو أي جهة مصنّعة للسيارات.

---

## English

### 1. New Appearance and Theme System

- A complete theme system that changes corners, buttons, fonts, colors, and backgrounds across every screen while keeping all functions unchanged.
- Two built-in themes: Win 11 Fluent and Apex Carbon.
- Theme Studio: create, edit, save, export, import, reset, and delete custom themes.
- New fonts: Cairo and Space Grotesk, alongside the default font.
- Center display option: a clock or a digital speedometer in the middle of the top bar, with the lights bar hidden when the speedometer is selected.
- Dashboard improvements: fuel percentage and liters, outside temperature, and clearer primary data indicators.

### 2. Main Screen Components

- Show or hide main screen sections: the lights bar, music card, vehicle controls, and quick apps dock.
- Arrange components directly on the car screen through edit mode.
- Remaining components keep their size and re-center automatically in the free space.
- The layout is saved and restored with backup and restore.

### 3. Shine Dashcam — 360° Camera Recording

- Full integration with the Shine Dashcam service to record 360° camera clips to external USB storage.
- Continuous loop recording, with the oldest clips recycled when free space runs low.
- Camera views: front only, rear and front, a four-camera grid, and 360° top-down with front.
- Selectable lens perspective and clip length.
- Automatic recording at boot or when the screen turns on with USB storage connected.
- Lock important clips to protect them from deletion.
- Recordings browser with clip playback.
- Local Wi-Fi gallery to browse and download clips from a phone without using internet data.
- Optional remote live view through Tailscale.

### 4. Safety and Navigation

- The speed alert now supports road speed limits through OpenStreetMap data, with an offline Egyptian speed-limit database.
- The fixed-limit option, voice alert, and music ducking remain available.
- GPS and navigation voice volume is adjusted automatically so Google Maps and navigation prompts stay clear above music.
- Improved fuel, tyre, and speed alerts and their messages.
- The trunk remains locked while the car is moving, and opening all windows while driving requires a press-and-hold.
- Safety alerts display more reliably over other apps.

### 5. Protection and Stability

- Stronger protection for application files and against tampering.
- Performance, stability, and startup improvements.
- Backup and restore continue to cover all supported settings.

### 6. Update Notes

- The update can be installed over previous releases.
- Backing up settings before updating is recommended.
- This release also includes the improvements from version 3.1.0: audio source switching from the MODE button, enhanced safety alerts, full backup and restore, widget page editing, the offline time guard, Smart 360, and Smart Lock.
- Requirements: Android 8.1 or newer, armv7 architecture, and a portrait 960×1080 display.
- This is an independent project, not affiliated with Dongfeng or any vehicle manufacturer.

## Editions

| Edition | Repository | UI | Model |
|---|---|---|---|
| **AR** | this repository | English + Arabic | Free |
| **RU** | [Titan-Launcher-RU](https://github.com/Saed-magdy/Titan-Launcher-RU) | English + Russian | Free + Titan PRO |

Both editions share the same package name (`com.dongfeng.shinecockpit`) and are signed with the head-unit platform key.

## Highlights (v3.2.28)

- Encrypted asset vault (ChaCha20 + HMAC-SHA256) with native `libtitancore.so`
- Arabic + English UI with full RTL layout
- 3D vehicle scene, CAN telemetry (speed, gear, fuel), climate, Shine Wave media
- Trip computer, weather (optional), speed and tyre warnings
- Smart 360 camera controls, Smart Lock, widget pages and Main Screen Components
- Offline time protection and a crash watchdog that restores the factory launcher if needed

## Install

1. Download the APK from Releases.
2. Install on the head unit:

   ```
   adb install -r Titan_Launcher_AR_v3.2.28.apk
   ```

   or copy the APK to a USB stick and open it on the car screen.
3. For the 360° dashcam suite, also install `Titan_Launcher_Service_Dashcam.apk` from the same release. The launcher detects it automatically; the AR edition needs no subscription.
4. Requirements: Android 8.1+ (API 27), armv7, portrait 960×1080 head unit.

## Titan PRO (RU edition)

Titan PRO is available for the RU edition. Activation is offline: open **Settings → Updates & Backup → Titan PRO Subscription**, copy the Car ID (`TITAN-XXXX-XXXX`), request a `TP1-...` code, then enter it and tap **Activate**.

## Safety

This is an independent project, not affiliated with, endorsed by, or supported by Dongfeng Motor, Qinggan, or any vehicle manufacturer. The launcher can send commands to the car (trunk, windows, sunroof, lights). It is provided **as is, without warranty**; you install and use it at your own risk. Do not operate the screen while driving.

## License

Titan Launcher is free for noncommercial use under the **PolyForm Noncommercial License 1.0.0** — see [LICENSE](LICENSE). Third-party components keep their own terms; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Contact

- Author: Dr. Saed
- Email: saedmagdysms@gmail.com

---

**Changelog file:** [CHANGELOG.md](CHANGELOG.md)
