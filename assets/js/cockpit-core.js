/**
 * ============================================================================
 * COCKPIT CORE — Shared State, Viewport Scaling & Localization (Phase 1)
 * ============================================================================
 * Zero dependency on Three.js so the launcher shell parses and renders
 * the HUD, clock, telemetry, controls, and audio card in < 80ms.
 */

/**
 * SECURITY: makes a piece of text safe to place inside the screen's HTML.
 *
 * App names, song titles, etc. come from outside (any installed app can choose its own name).
 * If a name contained HTML code such as <img onerror=...>, the screen would run it, and that
 * code could reach the car controls through AndroidBridge. This turns the special characters
 * (< > & " ') into harmless look-alikes, so the name is shown as plain text and never run.
 */
window.escapeHtml = function (text) {
  return String(text == null ? '' : text)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
};

window.isArabicLang = function () {
  try {
    if (typeof state !== 'undefined' && state && state.lang) return state.lang === 'ar';
    return (localStorage.getItem('shine_cockpit_lang') || '') === 'ar';
  } catch (e) { return false; }
};

window.isRussianLang = function () {
  try {
    if (typeof state !== 'undefined' && state && state.lang) return state.lang === 'ru';
    return (localStorage.getItem('shine_cockpit_lang') || '') === 'ru';
  } catch (e) { return false; }
};

window.stripMediaExtension = function (str) {
  if (!str || typeof str !== 'string') return str || '';
  return str.replace(/\.(mp3|m4a|flac|wav|aac|ogg|wma|ape|alac|opus|mp4)$/i, '').trim();
};

window.formatTimeSec = function (sec, localizeDigits) {
  if (!sec || isNaN(sec) || sec < 0) sec = 0;
  var mm = Math.floor(sec / 60);
  var ss = Math.floor(sec % 60);
  var res = (mm < 10 ? '0' + mm : String(mm)) + ':' + (ss < 10 ? '0' + ss : String(ss));
  if (localizeDigits && window.isArabicLang() && typeof window.toLangDigits === 'function') {
    return window.toLangDigits(res);
  }
  return res;
};

/* --- Deferred 3D Engine Shared Handles (populated by cockpit-3d.js) --- */
let clock = null;
let scene = null;
let camera = null;
let renderer = null;
let controls = null;
let carModel = null;
let nodes = {};
let hinges = {};
let leftLightMaterials = [];
let rightLightMaterials = [];
let trunkMaterial = null;
let lightTextures = {};
let wheelPivots = { flSteer: null, flRoll: null, frSteer: null, frRoll: null, rlRoll: null, rrRoll: null };
let wheelRollAngle = 0;
let currentSteerRad = 0;
let headlightBeamsGroup = null;
let volumetricBeamMeshes = [];
let volumetricBeamMaterial = null;
let plateTexture = null;

/* --- 3D Window & Sunroof Mesh Targets --- */
const windowMeshes = { fl: null, fr: null, rl: null, rr: null };
const windowOffsets = { fl: 0, fr: 0, rl: 0, rr: 0 };
const targetWindowOffsets = { fl: 0, fr: 0, rl: 0, rr: 0 };
const windowStates = { fl: false, fr: false, rl: false, rr: false };
const windowLastDirection = { fl: 'down', fr: 'down', rl: 'down', rr: 'down' };

let sunroofMesh = null;
let sunroofPivot = null;
const SUNROOF_PIVOT_X = 0;
const SUNROOF_PIVOT_Y = 737.0;
const SUNROOF_PIVOT_Z = 184.72;
let targetSunroofRotX = 0;
let targetSunroofPosZ = SUNROOF_PIVOT_Z;
let targetSunroofPosY = SUNROOF_PIVOT_Y;

/* --- Dynamic Paint Texture Handles --- */
let carPaintCanvas = null;
let carPaintCtx = null;
let carPaintTexture = null;
let rawCheqiImg = null;

/* --- Camera Orbit & Demand-Driven Render State --- */
let renderRequested = true;
let isUserInteracting = false;
const HERO_CAM_ANGLE = 0.713;
let HERO_CAM_POS = null;
const CAM_ORBIT_RADIUS = 6876.77;
const CAM_ORBIT_Y = 2100;
let CAM_TARGET = null;
let camTween = null;
let autoReturnTimer = null;
let autoReturnDeadlineMs = 0;
let isCanvasTouched = false;
let touchStartedAtMs = 0;
let idleRenderCountdown = 60;
let lastRenderTime = 0;
const targetFps = 60;
const frameInterval = 1000 / targetFps;

/* --- Hardware Cooldown & Sync Timers --- */
let flasherTimer = 0;
let flasherPhase = false;
let toastTimer = null;
let manualDoorLockUntil = { fl: 0, fr: 0, rl: 0, rr: 0, trunk: 0 };
let lastCanDoors = { fl: null, fr: null, rl: null, rr: null, trunk: null };
let lastCanLights = { lowBeam: null, highBeam: null, fogFront: null, posLight: null, hazard: null, dirL: false, dirR: false };
let manualSunroofCooldown = 0;
let srLongPressed = false;
let srPressTimer = null;
let sunroofInactivityTimer = null;
let manualLightCooldown = 0;

function requestRender() {
  idleRenderCountdown = 45;
  renderRequested = true;
  if (typeof window._wake3DLoop === 'function') window._wake3DLoop();
}

/* ============================================================================
   VIEWPORT AUTO-SCALING & SCROLL LOCK
   ============================================================================ */
function autoFitViewport() {
  const vp = document.getElementById('cockpit-viewport');
  if (!vp) return;
  const screenW = window.innerWidth;
  const screenH = window.innerHeight;
  const baseW = 960;
  const baseH = 1080;

  // Scale by WIDTH only and keep the design canvas at exactly 960 px wide.
  // Using Math.min(width, height) let a WebView whose viewport is shorter or
  // taller than 960:1080 widen the canvas and shrink every fixed gap, icon
  // and font ("compacted" look on the car). Width-locking guarantees the
  // 960 px design keeps identical horizontal spacing on every density/aspect.
  const scale = screenW / baseW;
  const scaledH = Math.max(baseH, screenH / scale);

  vp.style.transformOrigin = 'top left';
  vp.style.transform = `scale(${scale})`;
  vp.style.left = '0px';
  vp.style.top = '0px';
  vp.style.width = `${baseW}px`;
  vp.style.height = `${scaledH}px`;
}

window.addEventListener('scroll', function() {
  if (window.scrollX !== 0 || window.scrollY !== 0) window.scrollTo(0, 0);
}, { passive: false });

document.addEventListener('scroll', function() {
  if (document.documentElement.scrollTop !== 0) document.documentElement.scrollTop = 0;
  if (document.body.scrollTop !== 0) document.body.scrollTop = 0;
}, { passive: false });

/* ============================================================================
   CENTRAL APPLICATION STATE & FALLBACK MEDIA PRESETS
   ============================================================================ */
const state = {
  numFormat: (function() {
    try { return localStorage.getItem('shine_cockpit_num_format') || 'western'; } catch(e) { return 'western'; }
  })(),
  doors: { fl: 0, fr: 0, rl: 0, rr: 0, trunk: 0 },
  targetDoors: { fl: 0, fr: 0, rl: 0, rr: 0, trunk: 0 },
  lights: { dipped: false, main: false, fog: false, position: false },
  flashers: { left: false, right: false, hazard: false },
  sunroof: 'close',
  carColor: '#e2e8f0',
  roofOption: 'black',
  seatOption: 'sport',
  lipOption: 'orange',
  plateText: 'EGY | 123',
  lang: 'en',
  defaultPage: 'main',
  offlineTimeGuard: true,
  offlineTzMode: 'auto',
  tpmsSystemWarn: false,
  tpmsWarnings: { fl: false, fr: false, rl: false, rr: false },
  telemetry: {
    speed: 0,
    coolant: 90,
    ambient: 24,
    fuelCons: 6.2,
    range: 290,
    fuelPct: 31
  }
};

function showLauncherToast(msg, durationMs) {
  const el = document.getElementById('launcher-toast');
  if (!el) return;
  el.innerText = msg;
  el.style.display = 'block';
  if (toastTimer) clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    el.style.display = 'none';
  }, durationMs || 2400);
}

/* ============================================================================
   UNIFIED LOCALIZATION, ARABIC-INDIC DIGITS & APP NAME MAPPER
   ============================================================================ */
const AR_DIGITS = ['\u0660', '\u0661', '\u0662', '\u0663', '\u0664', '\u0665', '\u0666', '\u0667', '\u0668', '\u0669'];

window.toLangDigits = function(val) {
  const str = String(val === undefined || val === null ? '' : val);
  let useEastern = false;
  if (typeof state !== 'undefined' && state.numFormat) {
    useEastern = (state.numFormat === 'eastern');
  } else {
    try {
      useEastern = (localStorage.getItem('shine_cockpit_num_format') === 'eastern');
    } catch (e) {
      useEastern = false;
    }
  }
  if (!useEastern) return str;
  return str.replace(/[0-9]/g, function(d) { return AR_DIGITS[Number(d)]; });
};

window.setNumberFormat = function(fmt) {
  if (fmt !== 'eastern' && fmt !== 'western') fmt = 'western';
  if (typeof state !== 'undefined') state.numFormat = fmt;
  try { localStorage.setItem('shine_cockpit_num_format', fmt); } catch (e) {}

  const bWest = document.getElementById('num-fmt-western');
  const bEast = document.getElementById('num-fmt-eastern');
  if (fmt === 'eastern') {
    if (bEast) bEast.classList.add('active');
    if (bWest) bWest.classList.remove('active');
  } else {
    if (bWest) bWest.classList.add('active');
    if (bEast) bEast.classList.remove('active');
  }

  if (typeof updateClock === 'function') updateClock();
  if (typeof updateFuelDisplays === 'function') updateFuelDisplays();
  if (typeof renderFuelWarnLevels === 'function') renderFuelWarnLevels();
  if (typeof updateTpmsOverallBadge === 'function') updateTpmsOverallBadge();
  if (typeof renderQuickAppsDeck === 'function') renderQuickAppsDeck();
  if (typeof window.refreshShineWaveLanguage === 'function') {
    window.refreshShineWaveLanguage();
  }
  if (typeof requestRender === 'function') requestRender();
};

window.localizeAppNameBase = function(pkg, rawName, isAr) {
  const p = String(pkg || '').toLowerCase();
  const raw = String(rawName || '').replace(/\u00C3\u0082\u00C2\u00B0|\u00C2\u00B0/g, '\u00B0').trim();
  const r = raw.toLowerCase();
  if (isAr) {
    let arLabel = '';
    if (p === 'cam360' || r.includes('360')) arLabel = '\u0643\u0627\u0645\u064A\u0631\u0627 \u0663\u0666\u0660\u00B0 \u0627\u0644\u0645\u062D\u064A\u0637\u064A\u0629';
    else if (p === 'vehicle' || r.includes('vehicle control')) arLabel = '\u062A\u062D\u0643\u0645 \u0627\u0644\u0633\u064A\u0627\u0631\u0629';
    else if (p.includes('spotify') || r.includes('spotify')) arLabel = '\u0633\u0628\u0648\u062A\u064A\u0641\u0627\u064A';
    else if (p === 'music' || r === 'music' || r.includes('music player') || p.includes('music')) arLabel = '\u0645\u0634\u063A\u0644 \u0627\u0644\u0645\u0648\u0633\u064A\u0642\u0649';
    else if (p === 'maps' || p.includes('apps.maps') || r.includes('google maps') || r === 'maps') arLabel = '\u062E\u0631\u0627\u0626\u0637 \u062C\u0648\u062C\u0644';
    else if (p.includes('waze') || r.includes('waze')) arLabel = '\u0627\u0644\u0645\u0644\u0627\u062D\u0629 \u0648\u064A\u0632';
    else if (p.includes('youtube') || r.includes('youtube')) arLabel = '\u064A\u0648\u062A\u064A\u0648\u0628';
    else if (p === 'radar' || p.includes('radarbot') || r.includes('radar')) arLabel = '\u0643\u0627\u0634\u0641 \u0627\u0644\u0631\u0627\u062F\u0627\u0631';
    else if (p === 'video' || p.includes('vlc') || r.includes('video') || r === 'vlc') arLabel = '\u0645\u0634\u063A\u0644 \u0627\u0644\u0641\u064A\u062F\u064A\u0648';
    else if (p === 'radio' || r.includes('radio') || r.includes('fm')) arLabel = '\u0627\u0644\u0631\u0627\u062F\u064A\u0648';
    else if (p.includes('phone') || p.includes('dialer') || r.includes('bluetooth phone') || r === 'phone') arLabel = '\u0647\u0627\u062A\u0641 \u0627\u0644\u0628\u0644\u0648\u062A\u0648\u062B';
    else if (p.includes('zlink') || p.includes('carlink') || r.includes('carplay')) arLabel = '\u0622\u0628\u0644 \u0643\u0627\u0631\u0628\u0644\u0627\u064A';
    else if (p.includes('gearhead') || r.includes('android auto')) arLabel = '\u0623\u0646\u062F\u0631\u0648\u064A\u062F \u0623\u0648\u062A\u0648';
    else if (p.includes('dashcam') || r.includes('dashcam') || r.includes('dvr')) arLabel = '\u0643\u0627\u0645\u064A\u0631\u0627 \u0627\u0644\u062A\u0633\u062C\u064A\u0644';
    else if (p.includes('tpms') || r.includes('tpms') || r.includes('tyre pressure')) arLabel = '\u0636\u063A\u0637 \u0627\u0644\u0625\u0637\u0627\u0631\u0627\u062A';
    else if (p.includes('voice') || r.includes('voice assistant')) arLabel = '\u0627\u0644\u0645\u0633\u0627\u0639\u062F \u0627\u0644\u0635\u0648\u062A\u064A';
    else if (p.includes('.eq') || p.includes('dsp') || r.includes('equalizer') || r.includes(' eq')) arLabel = '\u0645\u0648\u0632\u0639 \u0627\u0644\u0635\u0648\u062A';
    else if (p.includes('ambient') || r.includes('ambient')) arLabel = '\u0627\u0644\u0625\u0636\u0627\u0621\u0629 \u0627\u0644\u0645\u062D\u064A\u0637\u064A\u0629';
    else if (p.includes('documentsui') || p.includes('file') || r.includes('file') || r === 'files') arLabel = '\u0645\u062F\u064A\u0631 \u0627\u0644\u0645\u0644\u0641\u0627\u062A';
    else if (p.includes('chrome') || r.includes('chrome')) arLabel = '\u0645\u062A\u0635\u0641\u062D \u0643\u0631\u0648\u0645';
    else if (p.includes('weather') || r.includes('weather')) arLabel = '\u0627\u0644\u0637\u0642\u0633';
    else if (p.includes('deskclock') || r.includes('clock')) arLabel = '\u0627\u0644\u0633\u0627\u0639\u0629 \u0648\u0627\u0644\u0645\u0646\u0628\u0647';
    else if (p.includes('gallery') || r.includes('gallery')) arLabel = '\u0645\u0639\u0631\u0636 \u0627\u0644\u0635\u0648\u0631';
    else if (p.includes('calculator') || r.includes('calculator')) arLabel = '\u0627\u0644\u0622\u0644\u0629 \u0627\u0644\u062D\u0627\u0633\u0628\u0629';
    else if (p.includes('vending') || r.includes('app store') || r.includes('play store')) arLabel = '\u0645\u062A\u062C\u0631 \u0627\u0644\u062A\u0637\u0628\u064A\u0642\u0627\u062A';
    else if (p.includes('settings') || r === 'settings' || r === 'system settings') arLabel = '\u0625\u0639\u062F\u0627\u062F\u0627\u062A \u0627\u0644\u0646\u0638\u0627\u0645';
    else if (p.includes('com.titan.pip') || p === 'pip' || r.includes('titan pip')) arLabel = '\u062A\u0642\u0633\u064A\u0645 \u0627\u0644\u0634\u0627\u0634\u0629 PiP';
    else if (p === 'clean' || r.includes('device care') || r.includes('ram')) arLabel = '\u062A\u0646\u0638\u064A\u0641 \u0627\u0644\u0630\u0627\u0643\u0631\u0629';
    else arLabel = raw;
    return window.toLangDigits(arLabel);
  }
  if (p.includes('com.titan.pip') || p === 'pip' || r.includes('titan pip')) return 'Titan PiP';
  return raw || 'App';
};

function localizeAppNameRu(pkg, rawName) {
  const p = String(pkg || '').toLowerCase();
  const raw = String(rawName || '').trim();
  const r = raw.toLowerCase();
  let ruLabel = '';
  if (p === 'cam360' || r.includes('360')) ruLabel = 'Камера 360°';
  else if (p === 'vehicle' || r.includes('vehicle control')) ruLabel = 'Управление автомобилем';
  else if (p.includes('spotify') || r.includes('spotify')) ruLabel = 'Spotify Музыка';
  else if (p === 'music' || r === 'music' || r.includes('music player') || p.includes('music')) ruLabel = 'Музыкальный плеер';
  else if (p === 'maps' || p.includes('apps.maps') || r.includes('google maps') || r === 'maps') ruLabel = 'Карты Google';
  else if (p.includes('waze') || r.includes('waze')) ruLabel = 'Waze Навигация';
  else if (p.includes('youtube') || r.includes('youtube')) ruLabel = 'YouTube';
  else if (p === 'radar' || p.includes('radarbot') || r.includes('radar')) ruLabel = 'Radarbot';
  else if (p === 'video' || p.includes('vlc') || r.includes('video') || r === 'vlc') ruLabel = 'Видеоплеер';
  else if (p === 'radio' || r.includes('radio') || r.includes('fm')) ruLabel = 'FM Радио';
  else if (p.includes('phone') || p.includes('dialer') || r.includes('bluetooth phone') || r === 'phone') ruLabel = 'Bluetooth Телефон';
  else if (p.includes('zlink') || p.includes('carlink') || r.includes('carplay')) ruLabel = 'CarPlay Link';
  else if (p.includes('gearhead') || r.includes('android auto')) ruLabel = 'Android Auto';
  else if (p.includes('dashcam') || r.includes('dashcam') || r.includes('dvr')) ruLabel = 'Видеорегистратор';
  else if (p.includes('tpms') || r.includes('tpms') || r.includes('tyre pressure')) ruLabel = 'Давление в шинах TPMS';
  else if (p.includes('voice') || r.includes('voice assistant')) ruLabel = 'Голосовой ассистент';
  else if (p.includes('.eq') || p.includes('dsp') || r.includes('equalizer') || r.includes(' eq')) ruLabel = 'Эквалайзер';
  else if (p.includes('ambient') || r.includes('ambient')) ruLabel = 'Подсветка';
  else if (p.includes('documentsui') || p.includes('file') || r.includes('file') || r === 'files') ruLabel = 'Файловый менеджер';
  else if (p.includes('chrome') || r.includes('chrome')) ruLabel = 'Браузер Chrome';
  else if (p.includes('weather') || r.includes('weather')) ruLabel = 'Погода';
  else if (p.includes('deskclock') || p.includes('clock')) ruLabel = 'Часы и будильники';
  else if (p.includes('gallery') || r.includes('gallery')) ruLabel = 'Галерея и медиа';
  else if (p.includes('calculator') || r.includes('calculator')) ruLabel = 'Калькулятор';
  else if (p.includes('vending') || r.includes('app store') || r.includes('play store')) ruLabel = 'Магазин приложений';
  else if (p.includes('settings') || r === 'settings' || r === 'system settings') ruLabel = 'Настройки системы';
  else if (p.includes('com.titan.pip') || p === 'pip' || r.includes('titan pip')) ruLabel = 'Titan PiP';
  else if (p === 'clean' || r.includes('device care') || r.includes('ram')) ruLabel = 'Очистка памяти';
  else return raw || 'App';
  return ruLabel;
}

window.localizeAppName = function(pkg, rawName, langOrIsAr) {
  let lang;
  if (langOrIsAr === true) lang = 'ar';
  else if (langOrIsAr === false) lang = 'en';
  else if (langOrIsAr === 'ar' || langOrIsAr === 'en' || langOrIsAr === 'ru') lang = langOrIsAr;
  else {
    try {
      if (typeof state !== 'undefined' && state.lang) lang = state.lang;
      else lang = localStorage.getItem('shine_cockpit_lang') || document.documentElement.lang || 'en';
    } catch (e) { lang = document.documentElement.lang || 'en'; }
  }
  if (lang !== 'ar' && lang !== 'en' && lang !== 'ru') lang = 'en';
  if (lang === 'ar') return window.localizeAppNameBase(pkg, rawName, true);
  if (lang === 'ru') return localizeAppNameRu(pkg, rawName);
  return window.localizeAppNameBase(pkg, rawName, false);
};

const I18N = {
  ar: {
    'm-title': 'الإعدادات',
    'connectivity_title': 'الاتصالات',
    'connectivity_cellular': 'شبكة الجوال',
    'connectivity_bluetooth': 'البلوتوث',
    'connectivity_wifi': 'واي فاي',
    'connectivity_connected': 'متصل',
    'connectivity_disconnected': 'غير متصل',
    'tab-lbl-vehicle': 'السيارة 3D',
    'tab-lbl-appearance': 'المظهر والصفحات',
    'tab-lbl-alerts': 'التنبيهات والقيادة',
    'tab-lbl-system': 'النظام والأداء',
    'tab-lbl-support': 'التحديثات والدعم',
    'tab-lbl-sc360': 'تحكم 360 الذكي',
    'tab-lbl-doorlock': 'تحكم الأقفال الذكي',
    'lbl-sc360-open-below': 'فتح الكاميرا أقل من',
    'desc-sc360-open-below': 'فتح كاميرا 360° أقل من هذه السرعة (كم/س)',
    'lbl-sc360-close-above': 'إغلاق الكاميرا أعلى من',
    'desc-sc360-close-above': 'إغلاق كاميرا 360° أعلى من هذه السرعة (كم/س)',
    'lbl-sc360-media': 'استمرار تشغيل الوسائط في الرجوع',
    'desc-sc360-media': 'صوت الوسائط أثناء الرجوع',
    'lbl-sc360-steer': 'كاميرا مقود القيادة',
    'desc-sc360-steer': 'تفعيل كاميرا مقود القيادة',
    'lbl-dl-1': 'قفل الأبواب أثناء القيادة (10 كم/س)',
    'desc-dl-1': 'قفل الأبواب أثناء القيادة فوق 10 كم/س',
    'lbl-dl-2': 'القفل عند الابتعاد',
    'desc-dl-2': 'قفل الأبواب عند ابتعاد السائق',
    'lbl-dl-3': 'التفعيل التلقائي عند الإيقاف',
    'desc-dl-3': 'فتح القفل تلقائياً عند إيقاف المحرك',
    'lbl-ui-theme': 'وضع القوائم والنوافذ',
    'desc-ui-theme': 'فاتح أو داكن أو تلقائي مع أنوار السيارة',
    'theme-mode-light': 'فاتح',
    'theme-mode-dark': 'داكن',
    'theme-mode-auto': 'تلقائي',
    'lbl-ui-accent': 'لون التمييز',
    'desc-ui-accent': 'لون الأزرار النشطة ومفاتيح التشغيل والمؤشرات',
    'lbl-bg-3d': 'خلفية شاشة السيارة 3D',
    'desc-bg-3d': 'تدريج أسود أو أبيض مع 11 لوناً أو تلقائي مع أنوار السيارة',
    'bg3d-mode-light': 'فاتح',
    'bg3d-mode-dark': 'داكن',
    'bg3d-mode-auto': 'تلقائي',
    'lbl-bg-wp': 'خلفية صفحات الويدجت',
    'desc-bg-wp': 'تخصيص مستقل عن شاشة السيارة 3D أو اختيار صورة من ملفات الشاشة',
    'wpbg-mode-same': 'نفس 3D',
    'wpbg-mode-light': 'فاتح',
    'wpbg-mode-dark': 'داكن',
    'wpbg-mode-auto': 'تلقائي',
    'wpbg-mode-image': 'صورة',
    'btn-wpbg-pick': 'اختيار صورة',
    'btn-wpbg-clear': 'إزالة',
    'lbl-default-page': 'الصفحة الافتراضية',
    'desc-default-page': 'متزامنة مع زر التعيين في الشريط السفلي',
    'wp-def-0': 'السيارة 3D',
    'wp-def-1': 'صفحة 1',
    'wp-def-2': 'صفحة 2',
    'lbl-widget-lock': 'قفل تعديل صفحات الويدجت',
    'desc-widget-lock': 'خيار اختياري لمنع تحريك أو حذف العناصر أثناء القيادة',
    'm-sec-lang': 'اللغة',
    'lang_cycle_title': 'تبديل اللغة',
    'lang-en': 'English',
        'lang-ar': 'العربية',
    'lang-ru': 'Русский',
    'm-sec-num-format': 'شكل الأرقام',
    'num-fmt-western': '1, 2, 3',
    'num-fmt-eastern': '١، ٢، ٣',
    'lbl-donate-title': '☕ لدعم استمرار وتطوير البرنامج',
    'lbl-donate-desc': 'امسح الرمز بكاميرا الهاتف للدعم عبر PayPal أو InstaPay',
    'm-sec-color': 'لون طلاء السيارة',
    'm-sec-roof': 'لون السقف',
    'roof-btn-black': 'سقف أسود',
    'roof-btn-body': 'لون الهيكل',
    'm-sec-seat': 'لون الفرش',
    'seat-btn-sport': 'رياضي ملون',
    'seat-btn-black': 'أسود بالكامل',
    'seat-btn-yellow': 'رياضي أصفر',
    'm-sec-lip': 'لمسة الصدام الأمامي',
    'lip-btn-orange': 'رياضي برتقالي',
    'lip-btn-yellow': 'رياضي أصفر',
    'color-pearl-white': 'أبيض لؤلؤي',
    'color-light-grey': 'رمادي فاتح',
    'color-dark-grey': 'رمادي داكن',
    'color-glossy-black': 'أسود لامع',
    'color-sky-blue': 'أزرق سماوي',
    'color-golden-yellow': 'أصفر ذهبي',
    'color-cyan-blue': 'أزرق فيروزي',
    'color-sage-pistachio': 'أخضر فستقي',
    'color-vibrant-orange': 'برتقالي حيوي',
    'color-blush-rose': 'وردي هادئ',
    'color-soft-lavender': 'بنفسجي فاتح',
    'color-mist-slate': 'رمادي ضبابي',
    'color-warm-sand': 'رملي دافئ',
    'color-pearl-silk': 'حرير لؤلؤي',
    'aria-decrease': 'تقليل',
    'aria-increase': 'زيادة',
    'm-sec-plate': 'نص لوحة السيارة',
    'lbl-check-updates': 'البحث عن تحديثات',
    'desc-check-updates': 'التحقق من وجود إصدارات جديدة على GitHub',
    'lbl-weather': 'الطقس على الشاشة الرئيسية',
    'desc-weather': 'يحتاج إنترنت. يُرسل اسم المدينة التي تختارها فقط (إلى Open-Meteo)، وليس موقع السيارة.',
    'btn-weather-find': 'بحث',
    'weather_city': 'المدينة: {c}', 'weather_nocity': 'اكتب اسم مدينتك ثم اضغط بحث', 'weather_notfound': 'لم يتم العثور على المدينة (أو لا يوجد إنترنت)',
    'weather_modal_disabled': 'الطقس غير مفعّل. فعّله واختر مدينة.',
    'weather_modal_no_city': 'اختر مدينة لعرض التوقعات.',
    'weather_modal_no_data': 'لا توجد بيانات طقس متاحة.',
    'weather_modal_error': 'تعذر عرض بيانات الطقس.',
    'quick-search-ph': 'ابحث عن تطبيق…',
    'weather-modal-title': 'توقعات الطقس', 'weather-close': 'إغلاق',
    'weather_rain': 'احتمال المطر: {r}٪',
    'weather_updated': 'آخر تحديث: {t}', 'weather_offline': 'وضع أوفلاين (آخر قراءة محفوظة)',
    'current_ver_tpl': 'الإصدار الحالي {v}',
    'lbl-ram-exclude': 'استثناءات تنظيف الذاكرة',
    'desc-ram-exclude': 'اختر تطبيقات لا تُغلق عند تنظيف الذاكرة (الخرائط والموسيقى محمية دائماً)',
    'btn-ram-exclude': 'اختيار التطبيقات',
    'ram-exclude-title': 'تطبيقات مستثناة من التنظيف',
    'ram-exclude-hint': 'تطبيقات الخرائط والموسيقى محمية تلقائياً. اختر أي تطبيقات إضافية لإبقائها قيد التشغيل:',
    'btn-ram-exclude-done': 'تم',
    'btn-check-updates': 'فحص الآن',
    'lbl-default-launcher': 'تعيين كلانشر افتراضي',
    'desc-default-launcher': 'تشغيل اللانشر تلقائياً مع زر الرئيسية',
    'lbl-settings-backup': 'نسخ واستعادة الإعدادات',
    'desc-settings-backup': 'احفظ إعدادات اللانشر على فلاشة USB أو ملف، واستعدها لاحقاً',
    'lbl-about': 'حول التطبيق وحقوق النشر',
    'desc-about': 'Titan Launcher — من تطوير د. سعيد',
    'btn-about-open': 'حول التطبيق',
    'credits-author': 'من تطوير د. سعيد',
    'credits-contact-prefix': 'للتواصل:',
    'credits-qr-alt': 'رمز الدعم',
    'btn-settings-backup': 'نسخ احتياطي',
    'btn-settings-restore': 'استعادة',
    'btn-restore-cancel': 'إلغاء',
    'btn-restore-confirm': 'استبدال',
    'backup_ok': '✓ تم حفظ الإعدادات',
    'backup_ok_where': '✓ تم حفظ الإعدادات في {w}',
    'backup_fail': 'تعذّر حفظ الإعدادات',
    'restore_bad': 'هذا الملف ليس نسخة احتياطية من Titan Launcher',
    'restore_none': 'لم يتم العثور على نسخة احتياطية',
    'restore_confirm': 'استبدال إعداداتك الحالية بهذه النسخة ({d})؟',
    'restore_done': '✓ تمت استعادة الإعدادات',
    'btn-set-default-launcher': 'تعيين الآن',
    'lbl-auto-boot': 'تشغيل تلقائي مع فتح الشاشة',
    'trip-title': 'كمبيوتر الرحلة', 'trip-close': 'إغلاق', 'lbl-fuel-price': 'سعر لتر الوقود',
    'lbl-trip-a-auto-reset': 'تصفير تلقائي للرحلة A بعد التوقف ساعتين',
    'trip_a': 'الرحلة A', 'trip_b': 'الرحلة B', 'trip_km': 'المسافة', 'trip_time': 'وقت القيادة', 'trip_fuel': 'الوقود المستهلك',
    'trip_avg': 'متوسط الاستهلاك', 'trip_cost': 'التكلفة', 'trip_avg_speed': 'متوسط السرعة', 'trip_max_speed': 'أقصى سرعة',
    'trip_reset': 'تصفير', 'trip_reset_confirm': 'اضغط مرة أخرى للتصفير',
    'trip_h': 'س', 'trip_min': 'د', 'trip_after5': 'بعد ٥ كم', 'trip_noprice': 'أدخل السعر', 'trip_l': 'لتر', 'trip_kmu': 'كم',
    'desc-auto-boot': 'فتح اللانشر تلقائياً عند إقلاع النظام',
    'lbl-watchdog': 'حماية إعادة التشغيل التلقائي',
    'desc-watchdog': 'إعادة التشغيل مرتين فقط عند أي خطأ، ثم التحويل للانشر السيارة الأصلي لمنع التعليق',
    'lbl-offline-time': 'تثبيت التوقيت المحلي بدون إنترنت',
    'desc-offline-time': 'منع رجوع الساعة للتوقيت الصيني عند انقطاع الشبكة',
    'offline_tz_choose': 'الشاشة على التوقيت الصيني: اختر توقيتك من الأزرار بالأسفل',
    'offline_tz_choose_toast': 'الساعة: اختر توقيتك من الإعدادات',
    'offline_tz_choose': 'الشاشة على التوقيت الصيني: اختر توقيتك من الأزرار بالأسفل',
    'offline_tz_choose_toast': 'الساعة: اختر توقيتك من الإعدادات',
    'tz-mode-auto': 'تلقائي',
    'tz-mode-utc2': 'شتوي UTC+2',
    'tz-mode-utc3': 'صيفي UTC+3',
    'tz-mode-utc4': 'UTC+4',
    'lbl-fuel-warn': 'تنبيه انخفاض الوقود',
    'desc-fuel-warn': 'رسالة تنبيه عندما ينخفض الوقود إلى هذه المستويات',
    'btn-fuel-warn-try': 'تجربة',
    'lbl-fuel-voice': 'صوت',
    'fuelwarn_novoice': 'لا يوجد صوت لهذه اللغة في السيارة، لذلك يُسمع صوت تنبيه بدلاً منه',
    'fuel-warn-mute': 'تذكير لاحقاً (كتم للرحلة)',
    'fuel_muted_toast': '✓ تم كتم تنبيه الوقود لهذه الرحلة',
    'fuel-warn-find': 'ابحث عن محطة وقود',
    'lbl-tyre-warn': 'تنبيه ضغط الإطارات',
    'desc-tyre-warn': 'رسالة تنبيه عند رصد خلل في ضغط الإطارات',
    'btn-tyre-warn-try': 'تجربة',
    'lbl-tyre-voice': 'صوت',
    'lbl-speed-alert': 'تنبيه السرعة',
    'lbl-mode-source': 'زرار MODE يبدّل مصادر تايتن',
    'desc-mode-source': 'الضغطة القصيرة تفتح دايرة المصادر الخمسة وتنقل المؤشر بصرياً مع كل ضغطة، ولا يتم التحويل الفعلي للصوت إلا بعد ثانيتين من آخر ضغطة. تعمل طالما اللانشر شغال حتى لو في الخلفية، والضغطة المطولة تظل ريستارت إجباري، وعند إغلاق اللانشر تماماً يرجع زرار MODE لعمله الأصلي.',
    'desc-speed-alert': 'تنبيه عند القيادة أسرع من هذه السرعة',
    'btn-speed-alert-try': 'تجربة',
    'lbl-speed-voice': 'صوت',
    'btn-speed-mode-fixed': 'سرعة محددة',
    'btn-speed-mode-adaptive': 'سرعة الطريق (Radarbot)',
    'lbl-speed-cd': 'تكرار التنبيه الصوتي',
    'btn-speed-cd-30': '30 ث',
    'btn-speed-cd-60': '60 ث',
    'btn-speed-cd-120': '120 ث',
    'speedalert_title': 'تنبيه السرعة',
    'speedalert_tpl': '⚠ السرعة فوق {s} كم/س',
    'speedalert_road_tpl': '⚠ تجاوزت سرعة الطريق {s} كم/س',
    'speed_unit': 'كم/س',
    'tyrewarn_title_tpl': '⚠ تحذير ضغط الإطارات',
    'tyrewarn_body_tpl': 'يوجد خلل في ضغط الإطار: {list}.\nيرجى فحص الإطارات وإعادة الضبط.',
    'tyrewarn_body_general': 'تم رصد انخفاض في ضغط أحد الإطارات.\nيرجى فحص جميع الإطارات وإعادة الضبط.',
    'tyre-warn-open-tpms': 'شاشة ضبط الإطارات',
    'tyre_fl': 'الأمامي الأيسر', 'tyre_fr': 'الأمامي الأيمن', 'tyre_rl': 'الخلفي الأيسر', 'tyre_rr': 'الخلفي الأيمن',
    'fuelwarn_title_tpl': '⛽ وقود منخفض',
    'fuelwarn_body_tpl': 'الوقود في الخزان {p}٪.\nخطط للتوقف في محطة وقود.',
    'fuelwarn_body_soon_tpl': 'الوقود في الخزان {p}٪.\nتزوّد بالوقود قريباً.',
    'quick-app-modal-title': 'اختر التطبيق',
    'quick-apps-empty': 'لا توجد تطبيقات مطابقة.',
    'btn-sr-open': 'فتح',
    'btn-sr-close': 'إغلاق',
    'btn-sr-tilt': 'إمالة',
    'btn-sr-stop': 'إيقاف',
    'lbl-lgt-hazard': 'تحذير',
    'lbl-lgt-fog': 'ضباب',
    'lbl-lgt-dipped': 'منخفض',
    'lbl-lgt-pos': 'جانبي',
    'lbl-lgt-main': 'عالي',
    'lbl-overlay-perm': 'تنبيهات السلامة فوق التطبيقات الأخرى',
    'desc-overlay-perm': 'عرض تنبيهات السرعة والوقود والإطارات فوق الخرائط والموسيقى والتطبيقات الأخرى',
    'overlay_perm_allowed': 'مسموح',
    'overlay_perm_not_allowed': 'غير مسموح',
    'btn-overlay-perm-allow': 'السماح',
    'overlay_perm_hint': 'فعّل «الظهور فوق التطبيقات الأخرى» لتيتان لتظهر تنبيهات السلامة فوق الخرائط والموسيقى.',
    'autosave_toast': '✓ تم الحفظ تلقائياً',
    'sum_off': 'متوقف',
    'sum_on': 'مفعّل',
    'sum_voice_on': 'الصوت مفعّل',
    'sum_voice_off': 'الصوت متوقف',
    'sum_weather_nocity': 'اختر مدينة',
    'sum_speed_fixed': 'حد ثابت',
    'sum_speed_road': 'حد الطريق (رادار)',
    'bgmode_light': 'فاتح',
    'bgmode_dark': 'داكن',
    'bgmode_auto': 'تلقائي (مع الأنوار)',
    'bgmode_same': 'مثل 3D',
    'bgmode_image': 'صورة',
    'tpms-card-title': 'ضغط الإطارات',
    'tpms_normal': 'الحالة سليمة',
    'tpms_warning': 'تحذير الضغط!',
    'tpms_reset_completed': 'تم إكمال إعادة ضبط TPMS',
    'tpms_reset_command_sent': 'تم إرسال أمر إعادة ضبط TPMS',
    'tpms_can_bus_sent': 'تم الإرسال عبر CAN Bus',
    'tpms-card-overlay-msg': '✓ تم ضبط ضغط الإطارات',
    'btn-reset-tpms': 'إعادة ضبط',
    'tpms-confirm-msg': 'يرجى التأكد أولاً من ضبط ضغط جميع الإطارات للمعدل الطبيعي',
    'btn-tpms-cancel': 'إلغاء',
    'btn-tpms-sure': 'تأكيد',
    'unit-inst-fuel': 'لتر / ١٠٠',
    'unit-range': 'كم',
    'unit-fuel-liters': 'لتر',
    'unit-ambient': '\u00B0\u0645',
    'lbl-fuel': 'الوقود',
    'lbl-ambient': 'الحرارة',
  },
  en: {
    'm-title': 'Settings',
    'connectivity_title': 'Connectivity',
    'connectivity_cellular': 'Cellular Network',
    'connectivity_bluetooth': 'Bluetooth',
    'connectivity_wifi': 'Wi-Fi',
    'connectivity_connected': 'Connected',
    'connectivity_disconnected': 'Disconnected',
    'tab-lbl-vehicle': 'Vehicle 3D',
    'tab-lbl-appearance': 'Appearance & Pages',
    'tab-lbl-alerts': 'Safety & Alerts',
    'tab-lbl-system': 'System & RAM',
    'tab-lbl-support': 'Updates & Backup',
    'tab-lbl-sc360': 'Smart 360 Control',
    'tab-lbl-doorlock': 'Smart Lock Control',
    'lbl-sc360-open-below': 'Open camera below',
    'desc-sc360-open-below': 'Open 360° camera below this speed (km/h)',
    'lbl-sc360-close-above': 'Close camera above',
    'desc-sc360-close-above': 'Close 360° camera above this speed (km/h)',
    'lbl-sc360-media': 'Keep media playing in reverse',
    'desc-sc360-media': 'Media audio during reverse',
    'lbl-sc360-steer': 'Steering Wheel Camera',
    'desc-sc360-steer': 'Enable the steering wheel camera',
    'lbl-dl-1': 'Lock doors while driving (10 km/h)',
    'desc-dl-1': 'Lock doors while driving above 10 km/h',
    'lbl-dl-2': 'Walk-away locking',
    'desc-dl-2': 'Lock doors when the driver walks away',
    'lbl-dl-3': 'Auto park activation / unlock on engine off',
    'desc-dl-3': 'Automatic unlock when the engine is switched off',
    'lbl-ui-theme': 'Menu & Popup Theme',
    'desc-ui-theme': 'Light, Dark, or Auto synced with car headlights',
    'theme-mode-light': 'Light',
    'theme-mode-dark': 'Dark',
    'theme-mode-auto': 'Auto',
    'lbl-ui-accent': 'Accent Color',
    'desc-ui-accent': 'Color of active controls, switches and highlights',
    'lbl-bg-3d': '3D Car Background',
    'desc-bg-3d': 'Black or White ambient gradient synced with headlights',
    'bg3d-mode-light': 'Light',
    'bg3d-mode-dark': 'Dark',
    'bg3d-mode-auto': 'Auto',
    'lbl-bg-wp': 'Widget Pages Background',
    'desc-bg-wp': 'Customize separately or choose an image wallpaper',
    'wpbg-mode-same': 'Same 3D',
    'wpbg-mode-light': 'Light',
    'wpbg-mode-dark': 'Dark',
    'wpbg-mode-auto': 'Auto',
    'wpbg-mode-image': 'Image',
    'btn-wpbg-pick': 'Choose Image',
    'btn-wpbg-clear': 'Remove',
    'lbl-default-page': 'Default Startup Page',
    'desc-default-page': 'Synced with the Home button on the bottom page bar',
    'wp-def-0': '3D Car',
    'wp-def-1': 'Page 1',
    'wp-def-2': 'Page 2',
    'lbl-widget-lock': 'Lock Widget Pages Layout',
    'desc-widget-lock': 'Optional: prevent accidental dragging or deletion while driving',
    'm-sec-lang': 'Language',
    'lang_cycle_title': 'Switch language',
    'lang-en': 'English',
    'lang-ar': 'العربية',
    'm-sec-color': 'Vehicle Paint Color',
    'm-sec-roof': 'Roof Color',
    'roof-btn-black': 'Two Tone',
    'roof-btn-body': 'One Tone',
    'm-sec-seat': 'Seat Upholstery Color',
    'seat-btn-sport': 'Sport Multi',
    'seat-btn-black': 'All Black',
    'seat-btn-yellow': 'Sport Yellow',
    'm-sec-lip': 'Front Bumper Lip Accent',
    'lip-btn-orange': 'Advance',
    'lip-btn-yellow': 'Sport',
    'color-pearl-white': 'Pearl White',
    'color-light-grey': 'Light Grey',
    'color-dark-grey': 'Dark Grey',
    'color-glossy-black': 'Pure Glossy Black',
    'color-sky-blue': 'Sky Blue',
    'color-golden-yellow': 'Golden Yellow',
    'color-cyan-blue': 'Cyan Blue',
    'color-sage-pistachio': 'Sage Pistachio',
    'color-vibrant-orange': 'Vibrant Orange',
    'color-blush-rose': 'Blush Rose',
    'color-soft-lavender': 'Soft Lavender',
    'color-mist-slate': 'Mist Slate',
    'color-warm-sand': 'Warm Sand',
    'color-pearl-silk': 'Pearl Silk',
    'aria-decrease': 'Decrease',
    'aria-increase': 'Increase',
    'm-sec-plate': 'License Plate Text',
    'lbl-check-updates': 'Check for Updates',
    'desc-check-updates': 'Check GitHub Releases for new APK versions',
    'lbl-weather': 'Weather on the Main Screen',
    'desc-weather': "Needs internet. Only the city you choose is sent (to Open-Meteo), never the car's position.",
    'btn-weather-find': 'Find',
    'weather_city': 'City: {c}', 'weather_nocity': 'Type your city and press Find', 'weather_notfound': 'City not found (or no internet)',
    'weather_modal_disabled': 'Weather is disabled. Enable it and choose a city.',
    'weather_modal_no_city': 'Choose a city to see the forecast.',
    'weather_modal_no_data': 'No weather data is available.',
    'weather_modal_error': 'Weather data could not be displayed.',
    'quick-search-ph': 'Search apps…',
    'weather-modal-title': 'Weather Forecast', 'weather-close': 'Close',
    'weather_rain': 'Rain chance: {r}%',
    'weather_updated': 'Last updated: {t}', 'weather_offline': 'Offline (saved forecast)',
    'current_ver_tpl': 'Current v{v}',
    'lbl-ram-exclude': 'Protected Apps (RAM Cleanup)',
    'desc-ram-exclude': 'Keep selected apps open when clearing memory (Maps & Music always protected)',
    'btn-ram-exclude': 'Select Apps',
    'ram-exclude-title': 'Protected Apps (RAM Cleanup)',
    'ram-exclude-hint': 'Navigation and music apps are always protected. Select extra apps to keep open:',
    'btn-ram-exclude-done': 'Done',
    'btn-check-updates': 'Check Now',
    'lbl-default-launcher': 'Default Home Launcher',
    'desc-default-launcher': 'Set Titan Launcher as default system home',
    'lbl-settings-backup': 'Back Up & Restore Settings',
    'desc-settings-backup': 'Save your launcher settings to a USB stick or a file, and load them back',
    'lbl-about': 'About & Copyright',
    'desc-about': 'Titan Launcher by Dr. Saed',
    'btn-about-open': 'About & Copyright',
    'credits-author': 'Created by Dr. Saed',
    'credits-contact-prefix': 'for more info contact me at',
    'credits-qr-alt': 'Donate QR',
    'btn-settings-backup': 'Back Up',
    'btn-settings-restore': 'Restore',
    'btn-restore-cancel': 'Cancel',
    'btn-restore-confirm': 'Replace',
    'backup_ok': '✓ Settings saved',
    'backup_ok_where': '✓ Settings saved to {w}',
    'backup_fail': 'Could not save the settings',
    'restore_bad': 'This file is not a Titan Launcher settings backup',
    'restore_none': 'No settings backup found',
    'restore_confirm': 'Replace your current settings with this backup ({d})?',
    'restore_done': '✓ Settings restored',
    'btn-set-default-launcher': 'Set Default',
    'lbl-auto-boot': 'Auto-Start on Boot / Screen',
    'trip-title': 'Trip Computer', 'trip-close': 'Close', 'lbl-fuel-price': 'Fuel price per litre',
    'lbl-trip-a-auto-reset': 'Auto-reset Trip A after 2h parked',
    'trip_a': 'Trip A', 'trip_b': 'Trip B', 'trip_km': 'Distance', 'trip_time': 'Driving time', 'trip_fuel': 'Fuel used',
    'trip_avg': 'Average', 'trip_cost': 'Cost', 'trip_avg_speed': 'Avg speed', 'trip_max_speed': 'Max speed',
    'trip_reset': 'Reset', 'trip_reset_confirm': 'Tap again to reset',
    'trip_h': 'h', 'trip_min': 'min', 'trip_after5': 'after 5 km', 'trip_noprice': 'enter price', 'trip_l': 'L', 'trip_kmu': 'km',
    'desc-auto-boot': 'Launch automatically on system boot / screen wake',
    'lbl-watchdog': 'Auto-Restart & Crash Loop Breaker',
    'desc-watchdog': 'Restart max 2 times on crash, then fallback to factory car launcher',
    'lbl-offline-time': 'Keep Local Time Offline',
    'desc-offline-time': 'Prevent reverting to China time when offline',
    'offline_tz_choose': 'Head unit is on China time: choose your time zone below',
    'offline_tz_choose_toast': 'Clock: choose your time zone in Settings',
    'offline_tz_choose': 'Head unit is on China time: choose your time zone below',
    'offline_tz_choose_toast': 'Clock: choose your time zone in Settings',
    'tz-mode-auto': 'Auto',
    'tz-mode-utc2': 'UTC+2',
    'tz-mode-utc3': 'UTC+3',
    'tz-mode-utc4': 'UTC+4',
    'lbl-fuel-warn': 'Low Fuel Warning',
    'desc-fuel-warn': 'Popup when the tank goes down to these levels',
    'btn-fuel-warn-try': 'Try',
    'lbl-fuel-voice': 'Voice',
    'fuelwarn_novoice': 'No voice for this language in the car, so a chime plays instead',
    'fuel-warn-mute': 'Mute for trip',
    'fuel_muted_toast': '✓ Low fuel warning muted for this trip',
    'fuel-warn-find': 'Find a petrol station',
    'lbl-tyre-warn': 'Tyre Pressure Warning',
    'desc-tyre-warn': 'Popup when the car reports a tyre warning',
    'btn-tyre-warn-try': 'Try',
    'lbl-tyre-voice': 'Voice',
    'lbl-speed-alert': 'Speed Alert',
    'lbl-mode-source': 'MODE Button Cycles Titan Sources',
    'desc-mode-source': 'A short press opens the five-source dial and moves the needle visually on every press; the actual audio switch happens two seconds after the last press. Works as long as Titan Launcher is running, even in the background. Long press is unchanged (force restart), and fully closing Titan Launcher restores the stock MODE behavior.',
    'desc-speed-alert': 'Alert when driving faster than this speed',
    'btn-speed-alert-try': 'Try',
    'lbl-speed-voice': 'Voice',
    'btn-speed-mode-fixed': 'Fixed Limit',
    'btn-speed-mode-adaptive': 'Road Limit (Radarbot)',
    'lbl-speed-cd': 'Voice Cooldown',
    'btn-speed-cd-30': '30s',
    'btn-speed-cd-60': '60s',
    'btn-speed-cd-120': '120s',
    'speedalert_title': 'Speed Alert',
    'speedalert_tpl': '⚠ Speed over {s} km/h',
    'speedalert_road_tpl': '⚠ Exceeded road limit {s} km/h',
    'speed_unit': 'km/h',
    'tyrewarn_title_tpl': '⚠ Tyre Pressure Warning',
    'tyrewarn_body_tpl': 'Abnormal tyre status: {list}.\nPlease check the tyres and reset TPMS.',
    'tyrewarn_body_general': 'Low tyre pressure warning from vehicle.\nPlease check all tyres and reset TPMS.',
    'tyre-warn-open-tpms': 'TPMS Screen',
    'tyre_fl': 'front-left', 'tyre_fr': 'front-right', 'tyre_rl': 'rear-left', 'tyre_rr': 'rear-right',
    'fuelwarn_title_tpl': '⛽ Low fuel',
    'fuelwarn_body_tpl': 'Fuel tank is at {p}%.',
    'fuelwarn_body_soon_tpl': 'Fuel tank is at {p}%.\nRefuel soon.',
    'quick-app-modal-title': 'Choose Application',
    'quick-apps-empty': 'No matching applications.',
    'btn-sr-open': 'Open',
    'btn-sr-close': 'Close',
    'btn-sr-tilt': 'Tilt',
    'btn-sr-stop': 'Stop',
    'lbl-lgt-hazard': 'Hazard',
    'lbl-lgt-fog': 'Fog',
    'lbl-lgt-dipped': 'Low beam',
    'lbl-lgt-pos': 'Parking',
    'lbl-lgt-main': 'High beam',
    'lbl-overlay-perm': 'Safety Alerts over Other Apps',
    'desc-overlay-perm': 'Show speed, fuel and tyre alerts above navigation, music and other apps',
    'overlay_perm_allowed': 'Allowed',
    'overlay_perm_not_allowed': 'Not allowed',
    'btn-overlay-perm-allow': 'Allow',
    'overlay_perm_hint': "Turn on 'Display over other apps' for Titan Launcher so safety alerts appear above navigation and music.",
    'autosave_toast': '✓ Saved automatically',
    'sum_off': 'Off',
    'sum_on': 'On',
    'sum_voice_on': 'Voice on',
    'sum_voice_off': 'Voice off',
    'sum_weather_nocity': 'Choose a city',
    'sum_speed_fixed': 'Fixed limit',
    'sum_speed_road': 'Road limit (radar)',
    'bgmode_light': 'Light',
    'bgmode_dark': 'Dark',
    'bgmode_auto': 'Auto (headlights)',
    'bgmode_same': 'Same as 3D',
    'bgmode_image': 'Image',
    'tpms-card-title': 'TPMS',
    'tpms_normal': 'NORMAL',
    'tpms_warning': 'WARNING!',
    'tpms_reset_completed': 'TPMS Reset Completed',
    'tpms_reset_command_sent': 'TPMS Reset Command Sent to CAN Bus',
    'tpms_can_bus_sent': 'CAN Bus Sent',
    'tpms-card-overlay-msg': '✓ TPMS RESET COMPLETED',
    'btn-reset-tpms': 'RESET',
    'tpms-confirm-msg': 'Please ensure the selected tire is inflated to normal first',
    'btn-tpms-cancel': 'Cancel',
    'btn-tpms-sure': 'Confirm',
    'unit-inst-fuel': 'L/100',
    'unit-range': 'km',
    'unit-fuel-liters': 'L',
    'unit-ambient': '°C',
    'lbl-fuel': 'FUEL',
    'lbl-ambient': 'OUTSIDE',
    'lang-ru': 'Русский',
    'm-sec-num-format': 'Number Format',
    'num-fmt-western': '1, 2, 3',
    'num-fmt-eastern': '١، ٢، ٣',
    'lbl-donate-title': '☕ Support Dev',
    'lbl-donate-desc': 'Scan with your phone camera to support via PayPal or InstaPay'
  },
  ru: {
    'm-title': 'Настройки',
    'connectivity_title': 'Подключения',
    'connectivity_cellular': 'Сотовая сеть',
    'connectivity_bluetooth': 'Bluetooth',
    'connectivity_wifi': 'Wi-Fi',
    'connectivity_connected': 'Подключено',
    'connectivity_disconnected': 'Отключено',
    'tab-lbl-vehicle': 'Авто 3D',
    'tab-lbl-appearance': 'Вид и страницы',
    'tab-lbl-alerts': 'Оповещения',
    'tab-lbl-system': 'Система и ОЗУ',
    'tab-lbl-support': 'Обновления',
    'tab-lbl-sc360': 'Управление 360',
    'tab-lbl-doorlock': 'Управление замками',
    'lbl-sc360-open-below': 'Открывать камеру ниже',
    'desc-sc360-open-below': 'Открывать камеру 360° ниже этой скорости (км/ч)',
    'lbl-sc360-close-above': 'Закрывать камеру выше',
    'desc-sc360-close-above': 'Закрывать камеру 360° выше этой скорости (км/ч)',
    'lbl-sc360-media': 'Музыка при движении назад',
    'desc-sc360-media': 'Воспроизведение музыки на заднем ходу',
    'lbl-sc360-steer': 'Камера рулевого колеса',
    'desc-sc360-steer': 'Включить камеру руля',
    'lbl-dl-1': 'Блокировка дверей при движении (10 км/ч)',
    'desc-dl-1': 'Блокировать двери при скорости выше 10 км/ч',
    'lbl-dl-2': 'Блокировка при выходе',
    'desc-dl-2': 'Блокировать двери, когда водитель уходит',
    'lbl-dl-3': 'Автоактивация / разблокировка',
    'desc-dl-3': 'Автоматическая разблокировка при выключении двигателя',
    'lbl-ui-theme': 'Тема меню и окон',
    'desc-ui-theme': 'Светлая, тёмная или авто с фарами авто',
    'theme-mode-light': 'Светлая',
    'theme-mode-dark': 'Тёмная',
    'theme-mode-auto': 'Авто',
    'lbl-ui-accent': 'Акцентный цвет',
    'desc-ui-accent': 'Цвет активных кнопок и переключателей',
    'lbl-bg-3d': 'Фон экрана 3D',
    'desc-bg-3d': 'Тёмный или светлый градиент или авто с фарами авто',
    'bg3d-mode-light': 'Светлый',
    'bg3d-mode-dark': 'Тёмный',
    'bg3d-mode-auto': 'Авто',
    'lbl-bg-wp': 'Фон страниц виджетов',
    'desc-bg-wp': 'Отдельный градиент или фото с памяти экрана',
    'wpbg-mode-same': 'Как 3D',
    'wpbg-mode-light': 'Светлый',
    'wpbg-mode-dark': 'Тёмный',
    'wpbg-mode-auto': 'Авто',
    'wpbg-mode-image': 'Фото',
    'btn-wpbg-pick': 'Выбрать фото',
    'btn-wpbg-clear': 'Удалить',
    'lbl-default-page': 'Стартовая страница',
    'desc-default-page': 'Синхронизировано с нижней панелью',
    'wp-def-0': 'Авто 3D',
    'wp-def-1': 'Стр. 1',
    'wp-def-2': 'Стр. 2',
    'lbl-widget-lock': 'Блокировка виджетов',
    'desc-widget-lock': 'Защита от случайного перемещения при езде',
    'm-sec-lang': 'Язык интерфейса',
    'lang_cycle_title': 'Сменить язык',
    'lang-en': 'English',
    'lang-ar': 'العربية',
    'lang-ru': 'Русский',
    'm-sec-num-format': 'Формат чисел',
    'num-fmt-western': '1, 2, 3',
    'num-fmt-eastern': '١، ٢، ٣',
    'm-sec-color': 'Цвет кузова',
    'm-sec-roof': 'Цвет крыши',
    'roof-btn-black': 'Двухцветный',
    'roof-btn-body': 'В цвет кузова',
    'm-sec-seat': 'Цвет обивки салона',
    'seat-btn-sport': 'Спорт мульти',
    'seat-btn-black': 'Полностью черный',
    'seat-btn-yellow': 'Спорт желтый',
    'm-sec-lip': 'Акцент переднего бампера',
    'lip-btn-orange': 'Advance (Оранжевый)',
    'lip-btn-yellow': 'Sport (Желтый)',
    'color-pearl-white': 'Жемчужно-белый',
    'color-light-grey': 'Светло-серый',
    'color-dark-grey': 'Тёмно-серый',
    'color-glossy-black': 'Чёрный глянец',
    'color-sky-blue': 'Небесно-голубой',
    'color-golden-yellow': 'Золотисто-жёлтый',
    'color-cyan-blue': 'Голубой',
    'color-sage-pistachio': 'Фисташковый',
    'color-vibrant-orange': 'Ярко-оранжевый',
    'color-blush-rose': 'Нежно-розовый',
    'color-soft-lavender': 'Мягкая лаванда',
    'color-mist-slate': 'Дымчато-серый',
    'color-warm-sand': 'Тёплый песок',
    'color-pearl-silk': 'Жемчужный шёлк',
    'aria-decrease': 'Уменьшить',
    'aria-increase': 'Увеличить',
    'm-sec-plate': 'Текст номерного знака',
    'lbl-check-updates': 'Проверка обновлений',
    'desc-check-updates': 'Проверить новые версии APK на GitHub',
    'lbl-weather': 'Погода на главном экране',
    'desc-weather': 'Нужен интернет. Отправляется только выбранный город (в Open-Meteo), не местоположение машины.',
    'btn-weather-find': 'Найти',
    'weather_city': 'Город: {c}', 'weather_nocity': 'Введите город и нажмите «Найти»', 'weather_notfound': 'Город не найден (или нет интернета)',
    'weather_modal_disabled': 'Погода отключена. Включите её и выберите город.',
    'weather_modal_no_city': 'Выберите город, чтобы увидеть прогноз.',
    'weather_modal_no_data': 'Данные о погоде недоступны.',
    'weather_modal_error': 'Не удалось отобразить данные о погоде.',
    'quick-search-ph': 'Поиск приложений…',
    'weather-modal-title': 'Прогноз погоды', 'weather-close': 'Закрыть',
    'weather_rain': 'Вероятность дождя: {r}%',
    'weather_updated': 'Обновлено: {t}', 'weather_offline': 'Офлайн (сохранённый прогноз)',
    'current_ver_tpl': 'Текущая v{v}',
    'lbl-ram-exclude': 'Исключения очистки ОЗУ',
    'desc-ram-exclude': 'Не закрывать выбранные приложения при очистке (Карты и музыка всегда защищены)',
    'btn-ram-exclude': 'Выбрать приложения',
    'ram-exclude-title': 'Защищённые приложения',
    'ram-exclude-hint': 'Навигация и музыка всегда защищены. Выберите дополнительные приложения:',
    'btn-ram-exclude-done': 'Готово',
    'btn-check-updates': 'Проверить',
    'lbl-default-launcher': 'Лаунчер по умолчанию',
    'desc-default-launcher': 'Сделать Titan Launcher главным экраном',
    'lbl-settings-backup': 'Резервная копия настроек',
    'desc-settings-backup': 'Сохранить настройки на USB-флешку или в файл и восстановить их',
    'lbl-about': 'О приложении и правах',
    'desc-about': 'Titan Launcher — разработчик: д-р Саед',
    'btn-about-open': 'О приложении',
    'credits-author': 'разработчик: д-р Саед',
    'credits-contact-prefix': 'для связи:',
    'credits-qr-alt': 'QR-код поддержки',
    'btn-settings-backup': 'Сохранить',
    'btn-settings-restore': 'Восстановить',
    'btn-restore-cancel': 'Отмена',
    'btn-restore-confirm': 'Заменить',
    'backup_ok': '✓ Настройки сохранены',
    'backup_ok_where': '✓ Настройки сохранены в {w}',
    'backup_fail': 'Не удалось сохранить настройки',
    'restore_bad': 'Это не резервная копия настроек Titan Launcher',
    'restore_none': 'Резервная копия не найдена',
    'restore_confirm': 'Заменить текущие настройки этой копией ({d})?',
    'restore_done': '✓ Настройки восстановлены',
    'btn-set-default-launcher': 'Назначить',
    'lbl-auto-boot': 'Автозапуск при старте / экране',
    'trip-title': 'Бортовой компьютер', 'trip-close': 'Закрыть', 'lbl-fuel-price': 'Цена литра топлива',
    'lbl-trip-a-auto-reset': 'Автосброс поездки A через 2 ч стоянки',
    'trip_a': 'Поездка A', 'trip_b': 'Поездка B', 'trip_km': 'Пробег', 'trip_time': 'Время в пути', 'trip_fuel': 'Расход топлива',
    'trip_avg': 'Средний расход', 'trip_cost': 'Стоимость', 'trip_avg_speed': 'Средняя скорость', 'trip_max_speed': 'Макс. скорость',
    'trip_reset': 'Сбросить', 'trip_reset_confirm': 'Нажмите ещё раз',
    'trip_h': 'ч', 'trip_min': 'мин', 'trip_after5': 'после 5 км', 'trip_noprice': 'введите цену', 'trip_l': 'л', 'trip_kmu': 'км',
    'desc-auto-boot': 'Автоматический запуск при включении экрана',
    'lbl-watchdog': 'Защита от сбоев (Watchdog)',
    'desc-watchdog': 'Перезапуск до 2 раз, затем возврат к заводскому лаунчеру',
    'lbl-offline-time': 'Сохранять местное время офлайн',
    'desc-offline-time': 'Не сбрасывать часы на китайское время без сети',
    'offline_tz_choose': 'Устройство на китайском времени: выберите часовой пояс ниже',
    'offline_tz_choose_toast': 'Часы: выберите часовой пояс в настройках',
    'offline_tz_choose': 'Устройство на китайском времени: выберите часовой пояс ниже',
    'offline_tz_choose_toast': 'Часы: выберите часовой пояс в настройках',
    'tz-mode-auto': 'Авто',
    'tz-mode-utc2': 'UTC+2',
    'tz-mode-utc3': 'UTC+3',
    'tz-mode-utc4': 'UTC+4',
    'lbl-fuel-warn': 'Предупреждение о топливе',
    'desc-fuel-warn': 'Окно, когда уровень в баке опускается до этих значений',
    'btn-fuel-warn-try': 'Тест',
    'lbl-fuel-voice': 'Голос',
    'fuelwarn_novoice': 'Нет голоса для этого языка, вместо него звучит сигнал',
    'fuel-warn-mute': 'Отложить на поездку',
    'fuel_muted_toast': '✓ Предупреждение о топливе скрыто до заправки',
    'fuel-warn-find': 'Найти АЗС',
    'lbl-tyre-warn': 'Предупреждение о шинах',
    'desc-tyre-warn': 'Окно при предупреждении системы шин',
    'btn-tyre-warn-try': 'Тест',
    'lbl-tyre-voice': 'Голос',
    'lbl-speed-alert': 'Предупреждение о скорости',
    'lbl-mode-source': 'Кнопка MODE переключает источники Titan',
    'desc-mode-source': 'Короткое нажатие открывает круг из пяти источников и визуально перемещает указатель при каждом нажатии; фактическое переключение звука происходит через две секунды после последнего нажатия. Работает, пока Titan Launcher запущен, даже в фоне. Долгое нажатие не изменяется (принудительная перезагрузка), а при полном закрытии Titan Launcher кнопка MODE возвращается к исходному поведению.',
    'desc-speed-alert': 'Сигнал, если скорость выше этой',
    'btn-speed-alert-try': 'Тест',
    'lbl-speed-voice': 'Голос',
    'btn-speed-mode-fixed': 'Заданный лимит',
    'btn-speed-mode-adaptive': 'Лимит дороги (Radarbot)',
    'lbl-speed-cd': 'Повтор голоса',
    'btn-speed-cd-30': '30с',
    'btn-speed-cd-60': '60с',
    'btn-speed-cd-120': '120с',
    'speedalert_title': 'Превышение скорости',
    'speedalert_tpl': '⚠ Скорость выше {s} км/ч',
    'speedalert_road_tpl': '⚠ Лимит дороги {s} км/ч',
    'speed_unit': 'км/ч',
    'tyrewarn_title_tpl': '⚠ Давление в шинах',
    'tyrewarn_body_tpl': 'Проблема с шиной: {list}.\nПроверьте шины и выполните сброс TPMS.',
    'tyrewarn_body_general': 'Обнаружено падение давления в шинах.\nПроверьте все шины и выполните сброс TPMS.',
    'tyre-warn-open-tpms': 'Экран TPMS',
    'tyre_fl': 'переднее левое', 'tyre_fr': 'переднее правое', 'tyre_rl': 'заднее левое', 'tyre_rr': 'заднее правое',
    'fuelwarn_title_tpl': '⛽ Мало топлива',
    'fuelwarn_body_tpl': 'В баке {p}%.\nЗапланируйте заправку.',
    'fuelwarn_body_soon_tpl': 'В баке {p}%.\nЗаправьтесь как можно скорее.',
    'quick-app-modal-title': 'Выберите приложение',
    'quick-apps-empty': 'Нет подходящих приложений.',
    'btn-sr-open': 'Открыть',
    'btn-sr-close': 'Закрыть',
    'btn-sr-tilt': 'Наклон',
    'btn-sr-stop': 'Стоп',
    'lbl-lgt-hazard': 'Аварийка',
    'lbl-lgt-fog': 'Туманки',
    'lbl-lgt-dipped': 'Ближний',
    'lbl-lgt-pos': 'Габариты',
    'lbl-lgt-main': 'Дальний',
    'lbl-overlay-perm': 'Предупреждения поверх других приложений',
    'desc-overlay-perm': 'Показывать предупреждения о скорости, топливе и шинах над навигацией, музыкой и другими приложениями',
    'overlay_perm_allowed': 'Разрешено',
    'overlay_perm_not_allowed': 'Не разрешено',
    'btn-overlay-perm-allow': 'Разрешить',
    'overlay_perm_hint': 'Включите «Поверх других приложений» для Titan, чтобы предупреждения появлялись над навигацией и музыкой.',
    'autosave_toast': '✓ Сохранено автоматически',
    'sum_off': 'Выкл.',
    'sum_on': 'Вкл.',
    'sum_voice_on': 'Голос вкл.',
    'sum_voice_off': 'Голос выкл.',
    'sum_weather_nocity': 'Выберите город',
    'sum_speed_fixed': 'Заданный лимит',
    'sum_speed_road': 'Лимит дороги (радар)',
    'bgmode_light': 'Светлый',
    'bgmode_dark': 'Тёмный',
    'bgmode_auto': 'Авто (фары)',
    'bgmode_same': 'Как 3D',
    'bgmode_image': 'Фото',
    'tpms-card-title': 'TPMS Давление в шинах',
    'tpms_normal': 'НОРМА',
    'tpms_warning': 'ВНИМАНИЕ!',
    'tpms_reset_completed': 'Сброс TPMS выполнен',
    'tpms_reset_command_sent': 'Команда сброса TPMS отправлена в CAN Bus',
    'tpms_can_bus_sent': 'Отправлено в CAN Bus',
    'tpms-card-overlay-msg': '✓ СБРОС TPMS ВЫПОЛНЕН',
    'btn-reset-tpms': 'СБРОС',
    'tpms-confirm-msg': 'Пожалуйста, убедитесь, что давление во всех шинах в норме',
    'btn-tpms-cancel': 'Отмена',
    'btn-tpms-sure': 'Подтвердить',
    'unit-inst-fuel': 'л/100',
    'unit-range': 'км',
    'unit-fuel-liters': 'л',
    'unit-ambient': '°C',
    'lbl-fuel': 'ТОПЛИВО',
    'lbl-ambient': 'УЛИЦА',
    'lbl-donate-title': '☕ Поддержать разработку',
    'lbl-donate-desc': 'Отсканируйте камерой смартфона для поддержки (PayPal / InstaPay)'
  }
};

const LANG_CYCLE_ORDER = ['ar', 'en', 'ru'];
const LANG_NATIVE_NAMES = { ar: 'العربية', en: 'English', ru: 'Русский' };

function updateLangCycleBtn() {
  const label = document.getElementById('btn-lang-cycle-label');
  if (label) label.innerText = LANG_NATIVE_NAMES[state.lang] || LANG_NATIVE_NAMES.en;
}

function cycleLanguage() {
  const idx = LANG_CYCLE_ORDER.indexOf(state.lang);
  const next = LANG_CYCLE_ORDER[(idx + 1) % LANG_CYCLE_ORDER.length] || 'en';
  setLanguage(next);
}
window.cycleLanguage = cycleLanguage;
window.updateLangCycleBtn = updateLangCycleBtn;

function setLanguage(lang) {
  if (lang !== 'ar' && lang !== 'en' && lang !== 'ru') lang = 'en';
  state.lang = lang;
  document.documentElement.lang = lang;
  try { localStorage.setItem('shine_cockpit_lang', lang); } catch (e) {}

  const dirTargets = [
    document.querySelector('.credits-modal-box'),
    document.getElementById('trip-box'),
    document.getElementById('modal-box-inner'),
    document.querySelector('#tpms-modal .modal-box'),
    document.getElementById('settings-restore-box'),
    document.querySelector('#tpms-confirm-modal .modal-box'),
    document.querySelector('#quick-app-select-modal .modal-box'),
    document.getElementById('fuel-warn-box'),
    document.getElementById('diag-review-box'),
    document.getElementById('privacy-box'),
    document.getElementById('diag-notice-box'),
    document.getElementById('weather-forecast-box'),
    document.getElementById('ram-exclude-box')
  ];

  updateLangCycleBtn();

  if (lang === 'ar') {
    dirTargets.forEach(box => {
      if (box) { box.classList.remove('ltr-mode'); box.classList.add('rtl-mode'); }
    });
  } else {
    dirTargets.forEach(box => {
      if (box) { box.classList.remove('rtl-mode'); box.classList.add('ltr-mode'); }
    });
  }

  // Sync number format button active states
  const curFmt = state.numFormat || 'western';
  const bWest = document.getElementById('num-fmt-western');
  const bEast = document.getElementById('num-fmt-eastern');
  if (bWest) bWest.classList.toggle('active', curFmt === 'western');
  if (bEast) bEast.classList.toggle('active', curFmt === 'eastern');

  const dict = I18N[lang];
  for (let id in dict) {
    const el = document.getElementById(id);
    if (el) {
      const txtSpan = el.querySelector('.sr-btn-text');
      if (txtSpan) txtSpan.innerText = dict[id];
      else el.innerText = dict[id];
    }
  }
  document.querySelectorAll('[data-i18n-title]').forEach(function(el) {
    const key = el.getAttribute('data-i18n-title');
    if (key && dict[key]) el.title = dict[key];
  });
  document.querySelectorAll('[data-i18n-aria]').forEach(function(el) {
    const key = el.getAttribute('data-i18n-aria');
    if (key && dict[key]) el.setAttribute('aria-label', dict[key]);
  });
  document.querySelectorAll('[data-i18n-alt]').forEach(function(el) {
    const key = el.getAttribute('data-i18n-alt');
    if (key && dict[key]) el.setAttribute('alt', dict[key]);
  });
  document.querySelectorAll('[data-i18n-placeholder]').forEach(function(el) {
    const key = el.getAttribute('data-i18n-placeholder');
    if (key && dict[key]) el.placeholder = dict[key];
  });
  if (typeof window.renderConnectivity === 'function') window.renderConnectivity();
  if (typeof renderSpeedAlertLimit === 'function') renderSpeedAlertLimit();
  if (typeof window.renderActiveSharedWarning === 'function') window.renderActiveSharedWarning();
  if (typeof refreshTripModal === 'function') {
    const tripModal = document.getElementById('trip-modal');
    if (tripModal && tripModal.style.display === 'flex') refreshTripModal();
  }
  if (typeof renderRestoreConfirm === 'function') renderRestoreConfirm();
  if (typeof updateAmbientDisplay === 'function' && typeof cachedAmbient !== 'undefined') {
    updateAmbientDisplay(cachedAmbient);
  }
  if (typeof updateFuelDisplays === 'function') updateFuelDisplays();
  if (typeof renderFuelWarnLevels === 'function') renderFuelWarnLevels();
  if (typeof renderSpeedAlertLimit === 'function') renderSpeedAlertLimit();
  if (typeof window.titanUpdateExpanderSummaries === 'function') window.titanUpdateExpanderSummaries();
  if (typeof window.refreshOverlayPermissionUi === 'function') window.refreshOverlayPermissionUi();
  if (typeof updateCanStatusBadge === 'function' && typeof cachedCanConnected !== 'undefined') {
    updateCanStatusBadge(cachedCanConnected);
  }
  if (typeof updateTpmsOverallBadge === 'function') updateTpmsOverallBadge();
  if (typeof updateClock === 'function') updateClock();
  if (typeof renderQuickAppsDeck === 'function') renderQuickAppsDeck();
  if (typeof window.renderQuickAppPicker === 'function') window.renderQuickAppPicker();
  if (typeof renderRamExcludeList === 'function') renderRamExcludeList();
  if (typeof refreshVersionBadge === 'function') refreshVersionBadge();
  if (typeof renderWeather === 'function') renderWeather();
  if (typeof window.renderWeatherSettings === 'function') window.renderWeatherSettings();
  if (typeof window.syncUiThemeToNative === 'function') window.syncUiThemeToNative();
  if (typeof window.refreshShineWaveLanguage === 'function') {
    window.refreshShineWaveLanguage();
  }
  if (typeof window.refreshDiagnosticsLanguage === 'function') {
    window.refreshDiagnosticsLanguage();
  }
  if (typeof window.refreshOverlayPermissionUi === 'function') window.refreshOverlayPermissionUi();

  idleRenderCountdown = 120;
  requestRender();
}
window.setLanguage = setLanguage;
