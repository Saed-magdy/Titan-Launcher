/* ShineWave Integrated Glass Studio - Pastel Smoked-Glass UI inside Titan Launcher.
   Features: Top-Left Ergonomic Offset Layout, Enlarged Driving Controls,
   Live Pastel Waveform Scrubber, Named Radio Presets, & Full Interactive Simulation.
*/
(function () {
  'use strict';

  var activeTab = 'LOCAL_MUSIC';
  var queueViewOpen = false;
  var localFolder = '';
  var localQuery = '';
  var localSearchOpen = false;
  var internetTab = 'arabic';
  var inetQuickFilter = 'arabic';
  var internetQuery = '';
  var inetSearchOpen = false;
  var appsQuery = '';
  var appsSearchOpen = false;
  var appsViewMode = 'queue';
  var btPairedOpen = false;
  var editingRadioName = '';
  var radioEditorOpen = false;
  var radioDialCleanup = null;
  var localSeekCleanup = null;
  var appsSeekCleanup = null;
  var btSeekCleanup = null;
  var bindTrackBtnLongPress = null;
  var cachedBtInfo = null;
  var cachedBtInfoTs = 0;
  var lastBtPanelSig = '';
  var lastSeenBtConnected = null;
  var localData = null;
  var radioData = null;
  var internetData = null;
  var appsData = null;
  var queueData = null;
  var lastExtQueueAutoReqTs = 0;
  var isUserScrubbing = false;

  var TABS = [
    { key: 'LOCAL_MUSIC',    en: 'USB & Files',    ar: 'فلاشة / ملفات',  ru: 'USB и файлы',       icon: 'M15 7v4h1v2h-3V5h2l-3-4-3 4h2v8H8v-2.07c.7-.37 1.2-1.08 1.2-1.93 0-1.21-.99-2.2-2.2-2.2-1.21 0-2.2.99-2.2 2.2 0 .85.5 1.56 1.2 1.93V13c0 1.11.89 2 2 2h3v3.05c-.71.37-1.2 1.1-1.2 1.95 0 1.22.99 2.2 2.2 2.2 1.21 0 2.2-.98 2.2-2.2 0-.85-.49-1.58-1.2-1.95V15h3c1.11 0 2-.89 2-2v-2h1V7h-4z' },
    { key: 'BLUETOOTH',      en: 'Bluetooth',      ar: 'بلوتوث',         ru: 'Bluetooth',         icon: 'M17.71 7.71L12 2h-1v7.59L6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 11 14.41V22h1l5.71-5.71-4.3-4.29 4.3-4.29zM13 5.83l1.88 1.88L13 9.59V5.83zm1.88 10.46L13 18.17v-3.76l1.88 1.88z' },
    { key: 'CAR_RADIO',      en: 'Car Radio',      ar: 'راديو السيارة',  ru: 'Радио авто',        icon: 'M3.24 6.15C2.51 6.43 2 7.17 2 8v12c0 1.1.89 2 2 2h16c1.11 0 2-.9 2-2V8c0-1.11-.89-2-2-2H8.3l8.26-3.34L15.88 1 3.24 6.15zM7 20c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3zm13-8h-2v-2h-2v2H4V8h16v4z' },
    { key: 'INTERNET_RADIO', en: 'Internet Radio', ar: 'راديو الإنترنت', ru: 'Онлайн радио',     icon: 'M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1 17.93c-3.95-.49-7-3.85-7-7.93 0-.62.08-1.21.21-1.79L9 15v1c0 1.1.9 2 2 2v1.93zm6.9-2.54c-.26-.81-1-1.39-1.9-1.39h-1v-3c0-.55-.45-1-1-1H8v-2h2c.55 0 1-.45 1-1V7h2c1.1 0 2-.9 2-2v-.41c2.93 1.19 5 4.06 5 7.41 0 2.08-.8 3.97-2.1 5.39z' },
    { key: 'EXTERNAL_APP',   en: 'Media Apps',     ar: 'تطبيقات الميديا',ru: 'Медиа приложения',  icon: 'M4 8h4V4H4v4zm6 12h4v-4h-4v4zm-6 0h4v-4H4v4zm0-6h4v-4H4v4zm6 0h4v-4h-4v4zm6-10v4h4V4h-4zm-6 4h4V4h-4v4zm6 6h4v-4h-4v4zm0 6h4v-4h-4v4z' }
  ];

  /* ---------- Interactive Desktop Simulation State (when AndroidBridge absent) ---------- */
  var simDb = {
    localTracks: [
      { id: 'sim_1', folder: '/USB/Arabic Hits', title: 'عكس اللي شايفينها', artist: 'عمرو دياب', durationSec: 245 },
      { id: 'sim_2', folder: '/USB/Arabic Hits', title: 'تملي معاك', artist: 'عمرو دياب', durationSec: 268 },
      { id: 'sim_3', folder: '/USB/Arabic Hits', title: 'أنا لحبيبي', artist: 'فيروز', durationSec: 215 },
      { id: 'sim_4', folder: '/USB/Chill Night', title: 'Midnight Highway Drive', artist: 'Synthwave', durationSec: 232 },
      { id: 'sim_5', folder: '/USB/Chill Night', title: 'Velvet Horizon', artist: 'Deep Chill', durationSec: 198 }
    ],
    localIdx: 0,
    radio: {
      radioType: 'FM', band: 'FM', freqKhz: 100600, scanning: false, status: 'إشارة قوية • ستيريو',
      lastFmFreq: 100600,
      lastAmFreq: 999,
      fmStations: [
        { name: 'نجوم FM', freq: 100600, favorite: true },
        { name: 'راديو 9090', freq: 90900, favorite: true },
        { name: 'راديو هيتس', freq: 88200, favorite: true },
        { name: 'ميجا FM', freq: 92700, favorite: false },
        { name: '', freq: 98200, favorite: false },
        { name: 'نغم FM', freq: 105300, favorite: false }
      ],
      amStations: [
        { name: 'البرنامج العام', freq: 819, favorite: true },
        { name: 'صوت العرب', freq: 621, favorite: true },
        { name: 'إذاعة القرآن الكريم', freq: 999, favorite: false }
      ],
      stations: [
        { name: 'نجوم FM', freq: 100600, favorite: true },
        { name: 'راديو 9090', freq: 90900, favorite: true },
        { name: 'راديو هيتس', freq: 88200, favorite: true },
        { name: 'ميجا FM', freq: 92700, favorite: false },
        { name: '', freq: 98200, favorite: false },
        { name: 'نغم FM', freq: 105300, favorite: false }
      ],
      dabItems: [
        { mediaId: 'dab_1', title: 'BBC Radio 1 DAB+' },
        { mediaId: 'dab_2', title: 'Nile FM Digital' }
      ]
    },
    internet: [
      { uuid: 'in_1', name: 'Nogoum FM 100.6', url: 'http://example.com/1', country: 'EG', bitrate: 128, tags: 'arabic,popular', favorite: true },
      { uuid: 'in_2', name: 'Rotana FM', url: 'http://example.com/2', country: 'SA', bitrate: 128, tags: 'arabic,popular', favorite: true },
      { uuid: 'in_3', name: 'Al-Jazeera Mubasher Audio', url: 'http://example.com/3', country: 'QA', bitrate: 96, tags: 'arabic,news', favorite: false },
      { uuid: 'in_4', name: 'Lounge Chillout Radio', url: 'http://example.com/4', country: 'FR', bitrate: 192, tags: 'popular,chill', favorite: false },
      { uuid: 'in_5', name: 'Holy Quran Cairo', url: 'http://example.com/5', country: 'EG', bitrate: 128, tags: 'arabic,quran', favorite: true },
      { uuid: 'in_6', name: 'ON Sport FM Live', url: 'http://example.com/6', country: 'EG', bitrate: 128, tags: 'arabic,sports', favorite: false }
    ],
    apps: [
      { pkg: 'com.qinggan.app.music', label: 'الموسيقى', icon: '', selected: false },
      { pkg: 'com.spotify.music', label: 'Spotify', icon: '', selected: true },
      { pkg: 'com.anghami', label: 'Anghami', icon: '', selected: false },
      { pkg: 'com.google.android.apps.youtube.music', label: 'YouTube Music', icon: '', selected: false }
    ],
    bluetooth: {
      enabled: true,
      connected: false,
      connectedDevice: null,
      pairedDevices: []
    }
  };

  function bridge() { return window.AndroidBridge || null; }
  function isAr() { return window.isArabicLang ? window.isArabicLang() : false; }
  function isRu() { return window.isRussianLang ? window.isRussianLang() : false; }
  function tri(arText, enText, ruText) { return isAr() ? arText : (isRu() ? ruText : enText); }
  function audioCount(count) {
    var n = Number(count) || 0;
    if (isAr()) {
      if (n === 1) return '1 ملف صوتي';
      if (n === 2) return 'ملفان صوتيان';
      if (n === 0) return '0 ملفات صوتية';
      if (n >= 3 && n <= 10) return n + ' ملفات صوتية';
      return n + ' ملفًا صوتيًا';
    }
    if (isRu()) {
      var mod10 = n % 10, mod100 = n % 100;
      var form = (mod10 === 1 && mod100 !== 11) ? 'трек' :
                 ((mod10 >= 2 && mod10 <= 4 && !(mod100 >= 12 && mod100 <= 14)) ? 'трека' : 'треков');
      return n + ' ' + form;
    }
    return n + ' audio track' + (n === 1 ? '' : 's');
  }
  window.titanAudioCount = audioCount;
  function fmtTime(sec) { return window.formatTimeSec ? window.formatTimeSec(sec, true) : '00:00'; }
  function escHtml(str) { return window.escapeHtml ? window.escapeHtml(str) : String(str || ''); }
  function supportsSeekAndModes(src) { return src === 'LOCAL_MUSIC' || src === 'EXTERNAL_APP'; }
  function showsPlaybackProgress(src) { return src === 'LOCAL_MUSIC' || src === 'EXTERNAL_APP' || src === 'BLUETOOTH'; }
  function canScrubSeekBar(src, card) {
    return src === 'LOCAL_MUSIC' || src === 'EXTERNAL_APP'
      || (src === 'BLUETOOTH' && (!bridge() || !!(card && card.btCanSeekTo)));
  }
  function canHoldStepSeek(src, card) {
    return src === 'LOCAL_MUSIC' || src === 'EXTERNAL_APP'
      || (src === 'BLUETOOTH' && (!bridge() || !!(card && (card.btCanSeekTo || card.btCanStepSeek))));
  }

  /* ---------- Auto Station Logo Fetcher (Radio Browser -> iTunes, localStorage cached) ---------- */
  var LOGO_CACHE_KEY = 'shinewave_station_logos_v1';
  var logoCache = {};
  var logoInFlight = {};
  var failedLogoUrls = {};
  try {
    var rawLogoCache = localStorage.getItem(LOGO_CACHE_KEY);
    if (rawLogoCache) {
      var parsedLogos = JSON.parse(rawLogoCache);
      if (parsedLogos && typeof parsedLogos === 'object') logoCache = parsedLogos;
    }
  } catch (e) {}

  function persistLogoCache() {
    try {
      var keys = Object.keys(logoCache);
      if (keys.length > 120) {
        keys.sort(function (a, b) {
          return ((logoCache[a] && logoCache[a].t) || 0) - ((logoCache[b] && logoCache[b].t) || 0);
        });
        for (var i = 0; i < keys.length - 120; i++) {
          delete logoCache[keys[i]];
        }
      }
      localStorage.setItem(LOGO_CACHE_KEY, JSON.stringify(logoCache));
    } catch (e) {}
  }

  function normalizeLogoKey(name) {
    var s = String(name || '').trim().toLowerCase();
    if (!s) return '';
    s = s.replace(/\b\d{2,4}(?:\.\d+)?\s*(?:mhz|khz|fm|am)?\b/gi, ' ');
    s = s.replace(/[^\w\u0600-\u06FF\u0400-\u04FF]+/g, ' ').trim();
    return s;
  }

  function stationInitials(name) {
    var s = String(name || '').trim();
    if (!s) return 'FM';
    var parts = s.split(/\s+/).filter(Boolean);
    if (parts.length >= 2) {
      return (parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase();
    }
    return s.slice(0, 2).toUpperCase();
  }

  function isValidLogoUrl(u) {
    if (typeof u !== 'string') return false;
    var s = u.trim();
    return (s.indexOf('https://') === 0 || s.indexOf('http://') === 0) && !failedLogoUrls[s];
  }

  function getCachedStationLogo(name, directFavicon) {
    if (isValidLogoUrl(directFavicon)) return directFavicon;
    var key = normalizeLogoKey(name);
    if (!key) return '';
    var entry = logoCache[key];
    if (entry && isValidLogoUrl(entry.u)) return entry.u;
    return '';
  }

  window.__swstLogoErr = function (img) {
    if (!img) return;
    var badUrl = img.getAttribute('data-src-url') || img.src || '';
    if (badUrl) failedLogoUrls[badUrl] = true;
    img.style.display = 'none';
    img.removeAttribute('src');
    var parent = img.parentNode;
    if (parent) {
      parent.classList.remove('has-logo');
      parent.classList.remove('has-art');
    }
  };

  function applyLogoToDom(normKey, url) {
    if (!normKey || !isValidLogoUrl(url)) return;
    var nodes = document.querySelectorAll('[data-logo-key]');
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      if (el.getAttribute('data-logo-key') !== normKey) continue;
      var img = el.querySelector('img');
      if (!img) continue;
      img.style.display = '';
      img.setAttribute('data-src-url', url);
      if (img.getAttribute('src') !== url) img.src = url;
      if (el.id === 'swst-inet-hub-core') el.classList.add('has-art');
      else el.classList.add('has-logo');
    }
  }

  function fetchStationLogo(stationName, onDone) {
    var key = normalizeLogoKey(stationName);
    if (!key || key.length < 2) {
      if (onDone) onDone('');
      return;
    }
    var entry = logoCache[key];
    if (entry) {
      if (isValidLogoUrl(entry.u)) {
        applyLogoToDom(key, entry.u);
        if (onDone) onDone(entry.u);
        return;
      }
      if (!entry.u && (Date.now() - (entry.t || 0)) < 86400000) {
        if (onDone) onDone('');
        return;
      }
    }
    if ((typeof navigator !== 'undefined' && navigator.onLine === false) || typeof fetch !== 'function') {
      if (onDone) onDone('');
      return;
    }
    if (logoInFlight[key]) {
      if (onDone) logoInFlight[key].push(onDone);
      return;
    }
    logoInFlight[key] = onDone ? [onDone] : [];

    function finish(url) {
      var cleanUrl = isValidLogoUrl(url) ? url : '';
      logoCache[key] = { u: cleanUrl, t: Date.now() };
      persistLogoCache();
      if (cleanUrl) applyLogoToDom(key, cleanUrl);
      var cbs = logoInFlight[key] || [];
      delete logoInFlight[key];
      for (var c = 0; c < cbs.length; c++) {
        try { cbs[c](cleanUrl); } catch (e) {}
      }
    }

    var q = encodeURIComponent(key);
    fetch('https://de1.api.radio-browser.info/json/stations/byname/' + q + '?limit=5&hidebroken=true')
      .then(function (res) { return res.ok ? res.json() : []; })
      .then(function (arr) {
        if (Array.isArray(arr)) {
          for (var i = 0; i < arr.length; i++) {
            if (arr[i] && isValidLogoUrl(arr[i].favicon)) {
              return arr[i].favicon;
            }
          }
        }
        return fetch('https://itunes.apple.com/search?term=' + q + '&limit=3')
          .then(function (r2) { return r2.ok ? r2.json() : {}; })
          .then(function (j2) {
            var resList = (j2 && j2.results) || [];
            for (var j = 0; j < resList.length; j++) {
              var art = resList[j] && (resList[j].artworkUrl100 || resList[j].artworkUrl60);
              if (isValidLogoUrl(art)) return art;
            }
            return '';
          });
      })
      .then(function (foundUrl) {
        finish(foundUrl || '');
      })
      .catch(function () {
        finish('');
      });
  }

  function renderStationAvatarHtml(name, directFavicon, extraCls) {
    var key = normalizeLogoKey(name);
    var url = getCachedStationLogo(name, directFavicon);
    var initials = stationInitials(name);
    return '<div class="swst-st-avatar' + (extraCls ? (' ' + extraCls) : '') + (url ? ' has-logo' : '') + '" data-logo-key="' + escHtml(key) + '">' +
      '<span class="swst-st-initials">' + escHtml(initials) + '</span>' +
      '<img class="swst-st-logo" alt=""' + (url ? (' data-src-url="' + escHtml(url) + '" src="' + escHtml(url) + '"') : '') + ' onerror="window.__swstLogoErr(this)">' +
    '</div>';
  }

  /* ---------- Simulation Helpers when no AndroidBridge ---------- */
  window.simSwitchShineWaveSource = function (key) {
    var m = window.ShineWaveCardState;
    if (!m) return;
    m.source = key;
    if (key === 'LOCAL_MUSIC') {
      var t = simDb.localTracks[simDb.localIdx] || simDb.localTracks[0];
      m.title = t.title; m.artist = t.artist; m.dur = t.durationSec; m.pos = 24; m.playing = true;
    } else if (key === 'BLUETOOTH') {
      m.title = 'Starboy - The Weeknd'; m.artist = 'Bluetooth Audio'; m.dur = 230; m.pos = 48; m.playing = true;
    } else if (key === 'CAR_RADIO') {
      var isAm = simDb.radio.band === 'AM';
      var stMatch = (simDb.radio.stations || []).filter(function (s) { return s.freq === simDb.radio.freqKhz; })[0];
      var fStr = isAm ? ('AM ' + simDb.radio.freqKhz + ' kHz') : ('FM ' + (simDb.radio.freqKhz / 1000).toFixed(1) + ' MHz');
      m.title = (stMatch && stMatch.name) ? (stMatch.name + ' · ' + fStr) : fStr;
      m.artist = 'راديو السيارة'; m.dur = 0; m.pos = 0;
      if (m.playing === undefined) m.playing = true;
    } else if (key === 'INTERNET_RADIO') {
      m.title = simDb.internet[0].name; m.artist = 'Internet Radio'; m.dur = 0; m.pos = 0; m.playing = true;
    } else if (key === 'EXTERNAL_APP') {
      var sel = simDb.apps.filter(function (a) { return a.selected; })[0] || simDb.apps[0];
      m.title = sel.label + ' — Now Playing'; m.artist = sel.label; m.dur = 205; m.pos = 18; m.playing = true;
    }
    if (typeof window.refreshShineWaveCardUI === 'function') window.refreshShineWaveCardUI();
    renderPlayerHeader();
  };

  window.simStepShineWaveTrack = function (delta) {
    var m = window.ShineWaveCardState;
    if (!m) return;
    if (m.source === 'LOCAL_MUSIC') {
      simDb.localIdx = (simDb.localIdx + delta + simDb.localTracks.length) % simDb.localTracks.length;
      window.simSwitchShineWaveSource('LOCAL_MUSIC');
    } else if (m.source === 'CAR_RADIO') {
      var isAm = simDb.radio.band === 'AM';
      var favPool = (simDb.radio.stations || []).filter(function (s) { return !!s.favorite; });
      var pool = (favPool.length ? favPool : (simDb.radio.stations || [])).slice().sort(function (a, b) {
        return a.freq - b.freq;
      });
      if (pool.length) {
        var curF = simDb.radio.freqKhz;
        var nextFreq = pool[0].freq;
        if (delta > 0) {
          var foundNext = false;
          for (var i = 0; i < pool.length; i++) {
            if (pool[i].freq > curF) { nextFreq = pool[i].freq; foundNext = true; break; }
          }
          if (!foundNext) nextFreq = pool[0].freq;
        } else {
          var foundPrev = false;
          for (var j = pool.length - 1; j >= 0; j--) {
            if (pool[j].freq < curF) { nextFreq = pool[j].freq; foundPrev = true; break; }
          }
          if (!foundPrev) nextFreq = pool[pool.length - 1].freq;
        }
        simDb.radio.freqKhz = nextFreq;
      } else {
        var step = isAm ? 9 : 100;
        var minF = isAm ? 531 : 87500;
        var maxF = isAm ? 1629 : 108000;
        simDb.radio.freqKhz = Math.max(minF, Math.min(maxF, simDb.radio.freqKhz + (delta * step)));
      }
      if (isAm) simDb.radio.lastAmFreq = simDb.radio.freqKhz;
      else simDb.radio.lastFmFreq = simDb.radio.freqKhz;
      m.playing = true;
      window.simSwitchShineWaveSource('CAR_RADIO');
      if (activeTab === 'CAR_RADIO') renderBody();
    }
  };

  function simBrowseLocal(folder, query) {
    var q = (query || '').trim().toLowerCase();
    var folders = [];
    var tracks = [];
    if (q) {
      tracks = simDb.localTracks.filter(function (t) {
        return t.title.toLowerCase().indexOf(q) >= 0 || t.artist.toLowerCase().indexOf(q) >= 0;
      });
    } else if (!folder) {
      folders = [
        { path: '/USB/Arabic Hits', name: 'Arabic Hits', count: 3 },
        { path: '/USB/Chill Night', name: 'Chill Night', count: 2 }
      ];
    } else {
      tracks = simDb.localTracks.filter(function (t) { return t.folder === folder; });
    }
    localData = {
      currentFolder: folder || '',
      currentFolderName: folder ? folder.split('/').pop() : '',
      parentFolder: '',
      totalTracks: simDb.localTracks.length,
      hasSavedQueue: true,
      folders: folders,
      tracks: tracks
    };
    renderBody();
  }

  /* ---------- DOM Creation ---------- */
  function ensureDom() {
    if (document.getElementById('sw-studio-overlay')) return;
    var overlay = document.createElement('div');
    overlay.id = 'sw-studio-overlay';
    overlay.className = 'interactive';
    overlay.innerHTML =
      '<div class="swst-panel" id="swst-panel">' +
        '<span class="swst-drag-handle" aria-hidden="true"></span>' +
        '<div class="swst-header" id="swst-header">' +
          '<button type="button" class="swst-header-brand" id="swst-brand-close" aria-label="Minimize Player" title="Minimize Player">' +
            '<div class="swst-brand-emblem"><svg viewBox="0 0 24 24"><path d="M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z"/></svg></div>' +
          '</button>' +
          '<div class="swst-tabs" id="swst-tabs"></div>' +
        '</div>' +
        '<div class="swst-body" id="swst-body"></div>' +
      '</div>';

    var viewport = document.getElementById('cockpit-viewport') || document.body;
    viewport.appendChild(overlay);

    var panel = document.getElementById('swst-panel');
    var brandCloseBtn = document.getElementById('swst-brand-close');
    if (brandCloseBtn) {
      brandCloseBtn.addEventListener('click', function (e) {
        e.stopPropagation();
        window.closeShineWaveStudio();
      });
    }

    var clickInsidePanel = false;
    var suppressPanelClickUntil = 0;
    if (panel) {
      panel.addEventListener('click', function (e) {
        clickInsidePanel = true;
        if (suppressPanelClickUntil && Date.now() < suppressPanelClickUntil) {
          if (e.cancelable) e.preventDefault();
          e.stopPropagation();
        }
      }, true);

      // Ergonomic swipe-down from top source bar or empty stage area (excludes dials, seekbars, buttons, scroll lists)
      var swipeActive = false;
      var swipeLocked = false;
      var swipeStartX = 0;
      var swipeStartY = 0;
      var swipeStartAt = 0;
      var swipePointerDown = false;

      function canStartSwipeDown(target) {
        if (!target || !target.closest) return false;
        if (target.closest('#swst-brand-close')) return false;
        var inHeader = !!target.closest('.swst-header');
        var inUpperStage = !!target.closest('.swst-bt-turntable-card, .swst-rotary-card');
        if (!inHeader && !inUpperStage) return false;
        if (inUpperStage) {
          if (target.closest('button, input, select, textarea, a, #swst-rotary-dial, .swst-loc-seek-hit, .swst-bt-seek-row')) {
            return false;
          }
        }
        if (target.closest('.swst-local-lists-scroll, .swst-bt-paired-list, .swst-radio-lists-scroll, .swst-inet-lists-scroll, .swst-apps-lists-scroll')) {
          return false;
        }
        return true;
      }

      function onSwipeStart(cx, cy, target) {
        swipeActive = canStartSwipeDown(target);
        swipeLocked = false;
        if (!swipeActive) return;
        swipeStartX = cx;
        swipeStartY = cy;
        swipeStartAt = Date.now();
      }

      function onSwipeMove(cx, cy, ev) {
        if (!swipeActive) return;
        var dx = cx - swipeStartX;
        var dy = cy - swipeStartY;
        if (!swipeLocked) {
          if (dy < -12 || (Math.abs(dx) > 18 && Math.abs(dx) >= dy)) {
            swipeActive = false;
            return;
          }
          if (dy > 16 && dy > Math.abs(dx) * 1.35) {
            swipeLocked = true;
          }
        }
        if (swipeLocked) {
          if (ev && ev.cancelable) ev.preventDefault();
        }
      }

      function onSwipeEnd(cy) {
        if (!swipeActive) return;
        var wasLocked = swipeLocked;
        var dy = cy - swipeStartY;
        var elapsed = Date.now() - swipeStartAt;
        swipeActive = false;
        swipeLocked = false;
        if (wasLocked) {
          suppressPanelClickUntil = Date.now() + 400;
          if (dy >= 55 || (dy >= 34 && elapsed < 260)) {
            window.closeShineWaveStudio();
          }
        }
      }

      panel.addEventListener('touchstart', function (e) {
        if (!e.touches || e.touches.length !== 1) { swipeActive = false; return; }
        onSwipeStart(e.touches[0].clientX, e.touches[0].clientY, e.target);
      }, { passive: true });
      panel.addEventListener('touchmove', function (e) {
        if (!swipeActive || !e.touches || !e.touches[0]) return;
        onSwipeMove(e.touches[0].clientX, e.touches[0].clientY, e);
      }, { passive: false });
      panel.addEventListener('touchend', function (e) {
        if (!swipeActive) return;
        var cy = (e.changedTouches && e.changedTouches[0]) ? e.changedTouches[0].clientY : swipeStartY;
        onSwipeEnd(cy);
      }, { passive: true });
      panel.addEventListener('touchcancel', function () {
        swipeActive = false;
        swipeLocked = false;
      }, { passive: true });

      panel.addEventListener('mousedown', function (e) {
        if (e.button !== 0) return;
        swipePointerDown = true;
        onSwipeStart(e.clientX, e.clientY, e.target);
      });
      window.addEventListener('mousemove', function (e) {
        if (!swipePointerDown || !swipeActive) return;
        onSwipeMove(e.clientX, e.clientY, e);
      });
      window.addEventListener('mouseup', function (e) {
        if (!swipePointerDown) return;
        swipePointerDown = false;
        onSwipeEnd(e.clientY);
      });
    }
    overlay.addEventListener('click', function (e) {
      var inside = clickInsidePanel || (panel && panel.contains(e.target));
      clickInsidePanel = false;
      if (!inside) window.closeShineWaveStudio();
    });

    var studioToastTimer = null;
    function showStudioToast(text) {
      var toast = document.getElementById('swst-seek-toast');
      if (!toast) {
        toast = document.createElement('div');
        toast.id = 'swst-seek-toast';
        toast.style.cssText = 'position:absolute;top:20px;left:50%;transform:translateX(-50%);background:rgba(12,29,40,0.95);color:#7dd3fc;padding:6px 18px;border-radius:18px;font-size:16px;font-weight:800;border:1px solid rgba(125,211,252,0.45);box-shadow:0 0 22px rgba(125,211,252,0.4);pointer-events:none;z-index:999;opacity:0;transition:opacity 0.18s,transform 0.18s;';
        var panel = document.getElementById('swst-panel');
        if (panel) panel.appendChild(toast);
      }
      toast.textContent = text;
      toast.style.opacity = '1';
      toast.style.transform = 'translateX(-50%) translateY(4px)';
      if (studioToastTimer) clearTimeout(studioToastTimer);
      studioToastTimer = setTimeout(function () {
        toast.style.opacity = '0';
        toast.style.transform = 'translateX(-50%) translateY(0)';
      }, 700);
    }
    window.showShineWaveStudioToast = showStudioToast;

    function bindStudioTrackBtnLongPress(btn, isNext) {
      if (!btn) return;
      var timer = null;
      var repeatTimer = null;
      var isLong = false;
      var moved = false;
      var hasTouch = false;
      var sx = 0, sy = 0;
      var lastTouchAt = 0;
      var HOLD_DELAY_MS = 850;
      var deltaSec = isNext ? 10 : -10;
      var btHoldActive = false;

      function doSeek() {
        var m = window.ShineWaveCardState || {};
        var curSrc = activeTab || m.source;
        if (!canHoldStepSeek(curSrc, m)) return;
        var b = bridge();
        if (curSrc === 'BLUETOOTH' && b && !m.btCanSeekTo) {
          if (!btHoldActive && typeof b.sendShineWaveCommand === 'function') {
            btHoldActive = true;
            b.sendShineWaveCommand(isNext ? 'bt_ff_start' : 'bt_rw_start');
          }
          showStudioToast(isNext
            ? tri('تقديم سريع ▶▶', 'Fast Forward ▶▶', 'Быстрая перемотка вперёд ▶▶')
            : tri('◀◀ ترجيع سريع', '◀◀ Rewind', '◀◀ Быстрая перемотка назад'));
          return;
        }
        if (b && typeof b.seekMediaBy === 'function') {
          b.seekMediaBy(deltaSec);
        } else if (b && typeof b.sendShineWaveCommand === 'function') {
          b.sendShineWaveCommand(isNext ? 'seek_forward' : 'seek_back');
        } else {
          var effDur = m.dur > 0 ? m.dur : 225;
          m.pos = Math.max(0, Math.min(effDur, (m.pos || 0) + deltaSec));
          window.syncShineWaveStudioTime(m.pos, effDur);
        }
        showStudioToast(deltaSec > 0 ? '+10s ▶▶' : '◀◀ -10s');
      }

      function start(e) {
        isLong = false;
        if (timer) clearTimeout(timer);
        if (repeatTimer) clearInterval(repeatTimer);
        var m = window.ShineWaveCardState || {};
        var curSrc = activeTab || m.source;
        if (!canHoldStepSeek(curSrc, m)) return;
        timer = setTimeout(function () {
          if (moved) return;
          isLong = true;
          doSeek();
          if (!(curSrc === 'BLUETOOTH' && bridge() && !m.btCanSeekTo)) {
            repeatTimer = setInterval(doSeek, 450);
          }
        }, HOLD_DELAY_MS);
      }

      function cancel() {
        if (timer) { clearTimeout(timer); timer = null; }
        if (repeatTimer) { clearInterval(repeatTimer); repeatTimer = null; }
        if (btHoldActive) {
          btHoldActive = false;
          var b = bridge();
          if (b && typeof b.sendShineWaveCommand === 'function') b.sendShineWaveCommand('bt_seek_stop');
        }
      }

      btn.addEventListener('touchstart', function (e) {
        hasTouch = true;
        moved = false;
        lastTouchAt = Date.now();
        if (e.touches && e.touches[0]) {
          sx = e.touches[0].clientX;
          sy = e.touches[0].clientY;
        }
        start(e);
      }, { passive: true });
      btn.addEventListener('touchmove', function (e) {
        if (moved || !e.touches || !e.touches[0]) return;
        if (Math.abs(e.touches[0].clientX - sx) > 10 || Math.abs(e.touches[0].clientY - sy) > 10) {
          moved = true;
          cancel();
        }
      }, { passive: true });
      btn.addEventListener('touchend', function (e) {
        lastTouchAt = Date.now();
        cancel();
        if (isLong) {
          if (e.cancelable) e.preventDefault();
          e.stopPropagation();
        }
      });
      btn.addEventListener('touchcancel', function () {
        lastTouchAt = Date.now();
        cancel();
        isLong = false;
        moved = false;
      }, { passive: true });
      btn.addEventListener('pointercancel', function () {
        cancel();
        isLong = false;
        moved = false;
      }, { passive: true });
      btn.addEventListener('mousedown', function (e) {
        if (hasTouch || (Date.now() - lastTouchAt < 1200)) return;
        if (e.button === 0) { moved = false; start(e); }
      });
      btn.addEventListener('mouseup', function (e) {
        if (hasTouch || (Date.now() - lastTouchAt < 1200)) return;
        cancel();
        if (isLong) {
          if (e.cancelable) e.preventDefault();
          e.stopPropagation();
        }
      });
      btn.addEventListener('mouseleave', function () {
        if (hasTouch || (Date.now() - lastTouchAt < 1200)) return;
        cancel();
      });

      btn.addEventListener('click', function (e) {
        e.stopPropagation();
        cancel();
        if (moved) {
          moved = false;
          isLong = false;
          return;
        }
        if (isLong) {
          isLong = false;
          return;
        }
        var b = bridge();
        if (b) b.sendShineWaveCommand(isNext ? 'next' : 'previous');
        else if (window.simStepShineWaveTrack) window.simStepShineWaveTrack(isNext ? 1 : -1);
      });
    }

    bindTrackBtnLongPress = bindStudioTrackBtnLongPress;
  }

  /* ---------- Public Lifecycle ---------- */
  window.openShineWaveStudio = function (tabKey) {
    ensureDom();
    activeTab = tabKey || (window.ShineWaveCardState && window.ShineWaveCardState.source) || 'LOCAL_MUSIC';
    queueViewOpen = false;
    appsViewMode = 'queue';
    document.body.classList.add('sw-studio-open');
    if (typeof window.setCar3DFrozen === 'function') {
      window.setCar3DFrozen(true);
    }
    var overlay = document.getElementById('sw-studio-overlay');
    overlay.classList.add('active');
    renderAll();
    loadTabData(activeTab);
  };

  var closeShieldUntil = 0;
  var closeShieldBound = false;
  var closeShieldTimer = null;
  function closeShieldBlocker(e) {
    if (closeShieldUntil && Date.now() < closeShieldUntil) {
      if (e.cancelable) e.preventDefault();
      e.stopPropagation();
      if (typeof e.stopImmediatePropagation === 'function') e.stopImmediatePropagation();
      return;
    }
    removeCloseTouchShield();
  }
  function removeCloseTouchShield() {
    if (!closeShieldBound) return;
    closeShieldBound = false;
    closeShieldUntil = 0;
    if (closeShieldTimer) { clearTimeout(closeShieldTimer); closeShieldTimer = null; }
    var evs = ['touchstart', 'touchend', 'pointerdown', 'pointerup', 'mousedown', 'click'];
    for (var i = 0; i < evs.length; i++) {
      window.removeEventListener(evs[i], closeShieldBlocker, true);
    }
  }
  function activateCloseTouchShield(ms) {
    closeShieldUntil = Date.now() + (ms || 380);
    if (!closeShieldBound) {
      closeShieldBound = true;
      var evs = ['touchstart', 'touchend', 'pointerdown', 'pointerup', 'mousedown', 'click'];
      for (var i = 0; i < evs.length; i++) {
        window.addEventListener(evs[i], closeShieldBlocker, true);
      }
    }
    if (closeShieldTimer) clearTimeout(closeShieldTimer);
    closeShieldTimer = setTimeout(removeCloseTouchShield, (ms || 380) + 40);
  }

  window.closeShineWaveStudio = function () {
    var overlay = document.getElementById('sw-studio-overlay');
    var wasActive = !!(overlay && overlay.classList.contains('active'));
    if (wasActive) activateCloseTouchShield(380);
    if (typeof radioDialCleanup === 'function') { radioDialCleanup(); radioDialCleanup = null; }
    if (typeof localSeekCleanup === 'function') { localSeekCleanup(); localSeekCleanup = null; }
    if (typeof appsSeekCleanup === 'function') { appsSeekCleanup(); appsSeekCleanup = null; }
    if (typeof btSeekCleanup === 'function') { btSeekCleanup(); btSeekCleanup = null; }
    if (bridge() && typeof bridge().sendShineWaveCommand === 'function') {
      bridge().sendShineWaveCommand('bt_seek_stop');
    }
    document.body.classList.remove('sw-studio-open');
    if (wasActive) {
      overlay.classList.remove('active');
    }
    if (typeof window.setCar3DFrozen === 'function') {
      window.setCar3DFrozen(false);
    }
  };

  window.refreshShineWaveStudioLanguage = function () {
    var overlay = document.getElementById('sw-studio-overlay');
    if (overlay && overlay.classList.contains('active')) {
      renderAll();
    }
  };

  window.syncShineWaveStudioState = function (m, j) {
    if (j && typeof j.btConnected === 'boolean') {
      if (lastSeenBtConnected !== null && lastSeenBtConnected !== j.btConnected) {
        cachedBtInfoTs = 0;
      }
      lastSeenBtConnected = j.btConnected;
    }
    var overlay = document.getElementById('sw-studio-overlay');
    if (overlay && overlay.classList.contains('active')) {
      renderPlayerHeader();
      if (activeTab === 'BLUETOOTH') {
        var btSeekHit = document.getElementById('swst-bt-seek-track');
        if (btSeekHit) {
          var cardState = j || window.ShineWaveCardState || {};
          var btDur = typeof cardState.duration === 'number' ? cardState.duration : (cardState.dur || 0);
          var ro = !(canScrubSeekBar('BLUETOOTH', cardState) && btDur > 0);
          btSeekHit.classList.toggle('is-readonly', ro);
          var btSeekInner = btSeekHit.querySelector('.swst-bt-seek-track');
          if (btSeekInner) btSeekInner.classList.toggle('is-readonly', ro);
        }
      }
      if (j && j.source === 'EXTERNAL_APP') {
        requestExternalQueueIfEmpty(false);
      }
    }
  };

  function setTextIfChanged(el, txt) {
    if (!el) return;
    var next = (txt === undefined || txt === null) ? '' : String(txt);
    if (el.textContent !== next) el.textContent = next;
  }

  function setImgIfChanged(imgEl, wrapEl, cls, url) {
    if (!imgEl) return;
    var next = (url && typeof url === 'string' && url.length > 0) ? url : '';
    var prev = imgEl.getAttribute('data-cur-src') || '';
    if (prev !== next) {
      imgEl.setAttribute('data-cur-src', next);
      if (next) imgEl.src = next;
      else imgEl.removeAttribute('src');
    }
    if (wrapEl && cls) wrapEl.classList.toggle(cls, !!next);
  }

  window.syncShineWaveStudioTime = function (posSec, durSec) {
    var overlay = document.getElementById('sw-studio-overlay');
    if (!overlay || !overlay.classList.contains('active')) return;
    var posTxt = fmtTime(posSec);
    var durTxt = durSec > 0 ? fmtTime(durSec) : '--:--';
    var ratio = durSec > 0 ? Math.max(0, Math.min(1, posSec / durSec)) : 0;
    var scaleVal = 'scaleX(' + ratio.toFixed(4) + ')';

    if (activeTab === 'BLUETOOTH') {
      setTextIfChanged(document.getElementById('swst-bt-pos'), posTxt);
      setTextIfChanged(document.getElementById('swst-bt-dur'), durTxt);
      var btFillEl = document.getElementById('swst-bt-seek-fill');
      if (btFillEl && btFillEl.style.transform !== scaleVal) btFillEl.style.transform = scaleVal;
    } else if (activeTab === 'LOCAL_MUSIC') {
      setTextIfChanged(document.getElementById('swst-loc-pos'), posTxt);
      setTextIfChanged(document.getElementById('swst-loc-dur'), durTxt);
      var locFillEl = document.getElementById('swst-loc-seek-fill');
      if (locFillEl && locFillEl.style.transform !== scaleVal) locFillEl.style.transform = scaleVal;
    } else if (activeTab === 'EXTERNAL_APP') {
      setTextIfChanged(document.getElementById('swst-apps-pos'), posTxt);
      setTextIfChanged(document.getElementById('swst-apps-dur'), durTxt);
      var appsFillEl = document.getElementById('swst-apps-seek-fill');
      if (appsFillEl && appsFillEl.style.transform !== scaleVal) appsFillEl.style.transform = scaleVal;
    }
  };

  function updateRotaryDialVisual(freqKhz, band) {
    var isAm = (band === 'AM');
    var min = isAm ? 531 : 87500;
    var max = isAm ? 1629 : 108000;
    var pct = Math.max(0, Math.min(1, (freqKhz - min) / (max - min)));
    var numEl = document.querySelector('#swst-rotary-dial .swst-freq-num') || document.querySelector('.swst-freq-num');
    if (numEl) numEl.textContent = isAm ? String(freqKhz) : (freqKhz / 1000).toFixed(1);
    var arcLen = (pct * 450.3).toFixed(1) + ' 540.4';
    var arcEl = document.getElementById('swst-dial-arc');
    var glowEl = document.getElementById('swst-dial-arc-glow');
    var needleEl = document.getElementById('swst-dial-needle');
    if (arcEl) arcEl.setAttribute('stroke-dasharray', arcLen);
    if (glowEl) glowEl.setAttribute('stroke-dasharray', arcLen);
    if (needleEl) needleEl.style.transform = 'rotate(' + (-150 + pct * 300).toFixed(1) + 'deg)';
  }

  /* ---------- Native Async Callbacks ---------- */
  window.ShineWaveSimDb = simDb;
  window.onShineWaveLocalData = function (data) {
    localData = data;
    if (activeTab === 'LOCAL_MUSIC') renderBody();
    if (typeof window.__onSwQuickPickerData === 'function') window.__onSwQuickPickerData('LOCAL_MUSIC', data);
  };
  window.onShineWaveRadioData = function (data) {
    radioData = data;
    if (activeTab === 'CAR_RADIO') {
      var activeEl = document.activeElement;
      if (activeEl && activeEl.id === 'swst-r-name-input') {
        var isDab = data && data.radioType === 'DAB';
        var isAm = data && data.band === 'AM' && !isDab;
        var numEl = document.querySelector('.swst-freq-num');
        var subEl = document.querySelector('.swst-freq-subname');
        if (numEl && data) numEl.textContent = isDab ? 'DAB+' : (isAm ? String(data.freqKhz) : (data.freqKhz / 1000).toFixed(1));
        if (!isDab && data && data.freqKhz) updateRotaryDialVisual(data.freqKhz, data.band || 'FM');
        if (subEl && data && !isDab) {
          var matchSt = (data.stations || []).filter(function (s) { return s.freq === data.freqKhz; })[0];
          var hasSaved = !!(matchSt && matchSt.name && matchSt.name.trim());
          var dispName = hasSaved
            ? matchSt.name.trim()
            : (isAm
                ? tri('راديو AM', 'AM Radio', 'Радио AM')
                : tri('راديو FM استيريو', 'FM Stereo', 'Радио FM стерео'));
          subEl.textContent = (matchSt && matchSt.favorite && hasSaved ? '★ ' : '') + dispName;
          subEl.classList.toggle('is-unnamed', !hasSaved);
        }
        if (!isDab && data && data.freqKhz) {
          requestRadioSuggestion(data.band || 'FM', data.freqKhz, false);
        }
      } else {
        renderBody();
      }
    }
    if (typeof window.__onSwQuickPickerData === 'function') window.__onSwQuickPickerData('CAR_RADIO', data);
  };
  window.onShineWaveInternetData = function (data) {
    internetData = data;
    if (activeTab === 'INTERNET_RADIO') renderBody();
    if (typeof window.__onSwQuickPickerData === 'function') window.__onSwQuickPickerData('INTERNET_RADIO', data);
  };
  window.onShineWaveAppsData = function (data) {
    appsData = data;
    if (activeTab === 'EXTERNAL_APP') renderBody();
    if (typeof window.__onSwQuickPickerData === 'function') window.__onSwQuickPickerData('EXTERNAL_APP', data);
  };
  window.onShineWaveQueueData = function (data) { queueData = data; if (queueViewOpen || (activeTab === 'EXTERNAL_APP' && appsViewMode === 'queue')) renderBody(); };

  function requestExternalQueueIfEmpty(force) {
    if (activeTab !== 'EXTERNAL_APP' || appsViewMode !== 'queue') return;
    var b = bridge();
    if (!b || typeof b.requestShineWaveQueue !== 'function') return;
    var hasExtQueue = !!(queueData && queueData.source === 'EXTERNAL_APP' && Array.isArray(queueData.items) && queueData.items.length > 0);
    if (hasExtQueue) return;
    var now = Date.now();
    if (!force && (now - lastExtQueueAutoReqTs) < 1200) return;
    lastExtQueueAutoReqTs = now;
    b.requestShineWaveQueue();
  }

  function loadTabData(tab) {
    var b = bridge();
    if (b) {
      if (tab === 'LOCAL_MUSIC' && b.browseShineWaveLocal) b.browseShineWaveLocal(localFolder, localQuery, false);
      else if (tab === 'BLUETOOTH') { getBluetoothInfo(true); renderBody(); }
      else if (tab === 'CAR_RADIO' && b.getShineWaveRadioState) b.getShineWaveRadioState();
      else if (tab === 'INTERNET_RADIO' && b.searchShineWaveInternetRadio) b.searchShineWaveInternetRadio(internetTab, internetQuery);
      else if (tab === 'EXTERNAL_APP') {
        if (b.getShineWaveExternalApps) b.getShineWaveExternalApps();
        if (appsViewMode === 'queue' && b.requestShineWaveQueue) {
          lastExtQueueAutoReqTs = Date.now();
          b.requestShineWaveQueue();
          setTimeout(function () { requestExternalQueueIfEmpty(true); }, 350);
          setTimeout(function () { requestExternalQueueIfEmpty(true); }, 1100);
        }
      }
      return;
    }
    // Browser simulation loaders
    if (tab === 'LOCAL_MUSIC') simBrowseLocal(localFolder, localQuery);
    else if (tab === 'CAR_RADIO') { radioData = simDb.radio; renderBody(); }
    else if (tab === 'INTERNET_RADIO') {
      internetData = { stations: simDb.internet.filter(function (s) {
        if (internetTab === 'favorites') return s.favorite;
        if (internetQuery) {
          var ql = internetQuery.toLowerCase();
          return s.name.toLowerCase().indexOf(ql) >= 0 ||
                 (s.tags && s.tags.toLowerCase().indexOf(ql) >= 0) ||
                 (s.country && s.country.toLowerCase().indexOf(ql) >= 0);
        }
        return true;
      }) };
      renderBody();
    } else if (tab === 'EXTERNAL_APP') {
      appsData = { apps: simDb.apps };
      if (!queueData) {
        queueData = { items: simDb.localTracks.map(function (t, i) { return { index: i, id: t.id, title: t.title, artist: t.artist, durationSec: t.durationSec, active: i === simDb.localIdx }; }) };
      }
      renderBody();
    }
  }

  function renderAll() {
    var panel = document.getElementById('swst-panel');
    if (panel) {
      panel.classList.toggle('rtl-mode', isAr());
      panel.classList.toggle('ltr-mode', !isAr());
    }
    var brandCloseBtn = document.getElementById('swst-brand-close');
    if (brandCloseBtn) {
      var minimizePlayer = tri('تصغير المشغّل', 'Minimize Player', 'Свернуть плеер');
      brandCloseBtn.title = minimizePlayer;
      brandCloseBtn.setAttribute('aria-label', minimizePlayer);
    }
    renderTabs();
    renderPlayerHeader();
    renderBody();
  }

  function renderTabs() {
    var tabsEl = document.getElementById('swst-tabs');
    if (!tabsEl) return;
    var ar = isAr();
    tabsEl.innerHTML = TABS.map(function (t) {
      var cls = 'swst-tab' + (t.key === activeTab ? ' active' : '');
      return '<button type="button" class="' + cls + '" data-tab="' + t.key + '">' +
        '<svg viewBox="0 0 24 24"><path d="' + t.icon + '"/></svg>' +
        '<span>' + (ar ? t.ar : (isRu() ? t.ru : t.en)) + '</span></button>';
    }).join('');
    tabsEl.querySelectorAll('.swst-tab').forEach(function (btn) {
      btn.addEventListener('click', function () {
        queueViewOpen = false;
        appsViewMode = 'queue';
        activeTab = btn.getAttribute('data-tab');
        if (typeof window.setShineWaveSource === 'function') {
          window.setShineWaveSource(activeTab);
        }
        renderTabs();
        renderPlayerHeader();
        renderBody();
        loadTabData(activeTab);
      });
    });
  }

  function triggerStudioPlayPause() {
    var mc = window.ShineWaveCardState || {};
    var nextPlay = !mc.playing;
    var outCmd = nextPlay ? 'play' : 'pause';
    mc.playing = nextPlay;
    if (window.refreshShineWaveCardUI) window.refreshShineWaveCardUI();
    renderPlayerHeader();
    var b = bridge();
    if (b && typeof b.sendShineWaveCommand === 'function') {
      b.sendShineWaveCommand(outCmd);
    }
  }

  function renderPlayerHeader() {
    var ar = isAr();
    var card = window.ShineWaveCardState || {};
    var curSrc = activeTab || card.source || 'LOCAL_MUSIC';
    var adv = supportsSeekAndModes(curSrc);
    if (!adv && queueViewOpen) queueViewOpen = false;
    var playPathD = card.playing ? 'M6 19h4V5H6v14zm8-14v14h4V5h-4z' : 'M8 5v14l11-7z';
    var playAria = card.playing ? (ar ? 'إيقاف' : (isRu() ? 'Пауза' : 'Pause')) : (ar ? 'تشغيل' : (isRu() ? 'Воспр.' : 'Play'));
    var validArt = (card.albumArt && card.albumArt.length > 30) ? card.albumArt : '';

    if (activeTab === 'EXTERNAL_APP') {
      var aStage = document.getElementById('swst-apps-stage');
      var aPlayBtn = document.getElementById('swst-apps-play');
      var aPlayPath = document.getElementById('swst-apps-play-path');
      var aTitle = document.getElementById('swst-apps-title');
      var aArtist = document.getElementById('swst-apps-artist');
      var aCore = document.getElementById('swst-apps-hub-core');
      var aArt = document.getElementById('swst-apps-art');
      var aShuf = document.getElementById('swst-apps-shuffle');
      var aRep = document.getElementById('swst-apps-repeat');
      var aQ = document.getElementById('swst-apps-queue');
      if (aStage) aStage.classList.toggle('is-playing', !!card.playing);
      if (aPlayBtn) {
        aPlayBtn.classList.toggle('playing', !!card.playing);
        if (aPlayBtn.getAttribute('aria-label') !== playAria) aPlayBtn.setAttribute('aria-label', playAria);
      }
      if (aPlayPath && aPlayPath.getAttribute('d') !== playPathD) aPlayPath.setAttribute('d', playPathD);
      setTextIfChanged(aTitle, card.title || (ar ? 'تطبيقات الميديا' : (isRu() ? 'Медиа приложения' : 'Media Apps')));
      setTextIfChanged(aArtist, card.artist || '');
      if (aCore && aArt) setImgIfChanged(aArt, aCore, 'has-art', validArt);
      if (aShuf) aShuf.classList.toggle('shuffle-active', !!card.shuffle);
      if (aRep) {
        var aMode = card.repeatMode || 'OFF';
        aRep.classList.toggle('repeat-all', aMode === 'ALL');
        aRep.classList.toggle('repeat-one', aMode === 'ONE');
        var aTag = aRep.querySelector('.swst-rep-one-tag');
        if (aTag) aTag.style.display = (aMode === 'ONE') ? 'inline-flex' : 'none';
      }
      if (aQ) aQ.classList.toggle('queue-active', appsViewMode === 'queue');
      window.syncShineWaveStudioTime(card.pos || 0, card.dur || 0);
      return;
    }
    if (activeTab === 'INTERNET_RADIO') {
      var iStage = document.getElementById('swst-inet-live-stage');
      var iPlayBtn = document.getElementById('swst-inet-play');
      var iPlayPath = document.getElementById('swst-inet-play-path');
      var iTitle = document.getElementById('swst-inet-title');
      var iSub = document.getElementById('swst-inet-sub');
      var iCore = document.getElementById('swst-inet-hub-core');
      var iArt = document.getElementById('swst-inet-art');
      if (iStage) iStage.classList.toggle('is-playing', !!card.playing);
      if (iPlayBtn) {
        iPlayBtn.classList.toggle('playing', !!card.playing);
        if (iPlayBtn.getAttribute('aria-label') !== playAria) iPlayBtn.setAttribute('aria-label', playAria);
      }
      if (iPlayPath && iPlayPath.getAttribute('d') !== playPathD) iPlayPath.setAttribute('d', playPathD);
      setTextIfChanged(iTitle, card.title || (ar ? 'راديو الإنترنت' : (isRu() ? 'Онлайн радио' : 'Internet Radio')));
      setTextIfChanged(iSub, card.artist || (ar ? 'اختر محطة للبث المباشر' : (isRu() ? 'Выберите станцию' : 'Select a live station')));
      if (iCore && iArt) {
        var hdrKey = normalizeLogoKey(card.title || '');
        if (iCore.getAttribute('data-logo-key') !== hdrKey) iCore.setAttribute('data-logo-key', hdrKey);
        var hdrArt = validArt || getCachedStationLogo(card.title || '', '');
        if (hdrArt) {
          if (iArt.style.display !== '') iArt.style.display = '';
          if (iArt.getAttribute('data-src-url') !== hdrArt) iArt.setAttribute('data-src-url', hdrArt);
          setImgIfChanged(iArt, iCore, 'has-art', hdrArt);
        } else {
          setImgIfChanged(iArt, iCore, 'has-art', '');
          if (card.title) fetchStationLogo(card.title);
        }
      }
      return;
    }
    if (activeTab === 'LOCAL_MUSIC') {
      var locStage = document.getElementById('swst-loc-vinyl-stage');
      var locPlayBtn = document.getElementById('swst-loc-play');
      var locPlayPath = document.getElementById('swst-loc-play-path');
      var locTitle = document.getElementById('swst-loc-title');
      var locArtist = document.getElementById('swst-loc-artist');
      var locLbl = document.getElementById('swst-loc-vinyl-label');
      var locArt = document.getElementById('swst-loc-vinyl-art');
      var locShuf = document.getElementById('swst-loc-shuffle');
      var locRep = document.getElementById('swst-loc-repeat');
      var locQ = document.getElementById('swst-loc-queue');
      if (locStage) locStage.classList.toggle('is-playing', !!card.playing);
      if (locPlayBtn) {
        locPlayBtn.classList.toggle('playing', !!card.playing);
        if (locPlayBtn.getAttribute('aria-label') !== playAria) locPlayBtn.setAttribute('aria-label', playAria);
      }
      if (locPlayPath && locPlayPath.getAttribute('d') !== playPathD) locPlayPath.setAttribute('d', playPathD);
      setTextIfChanged(locTitle, card.title || (ar ? 'مشغل الصوتيات' : (isRu() ? 'Аудиоплеер' : 'ShineWave Audio')));
      setTextIfChanged(locArtist, card.artist || (ar ? 'فلاشة / ملفات محلية' : (isRu() ? 'USB и файлы' : 'USB & Local Files')));
      if (locLbl && locArt) setImgIfChanged(locArt, locLbl, 'has-art', validArt);
      if (locShuf) locShuf.classList.toggle('shuffle-active', !!card.shuffle);
      if (locRep) {
        var rMode = card.repeatMode || 'OFF';
        locRep.classList.toggle('repeat-all', rMode === 'ALL');
        locRep.classList.toggle('repeat-one', rMode === 'ONE');
        var rTag = locRep.querySelector('.swst-rep-one-tag');
        if (rTag) rTag.style.display = (rMode === 'ONE') ? 'inline-flex' : 'none';
      }
      if (locQ) locQ.classList.toggle('queue-active', !!queueViewOpen);
      window.syncShineWaveStudioTime(card.pos || 0, card.dur || 0);
      return;
    }
    if (activeTab === 'BLUETOOTH') {
      var btStage = document.getElementById('swst-bt-vinyl-stage');
      var btPlayBtn = document.getElementById('swst-bt-play');
      var btPlayPath = document.getElementById('swst-bt-play-path');
      var btTitle = document.getElementById('swst-bt-title');
      var btArtist = document.getElementById('swst-bt-artist');
      var btLbl = document.getElementById('swst-bt-vinyl-label');
      var btArt = document.getElementById('swst-bt-vinyl-art');
      if (btStage) btStage.classList.toggle('is-playing', !!card.playing);
      if (btPlayBtn) {
        btPlayBtn.classList.toggle('playing', !!card.playing);
        if (btPlayBtn.getAttribute('aria-label') !== playAria) btPlayBtn.setAttribute('aria-label', playAria);
      }
      if (btPlayPath && btPlayPath.getAttribute('d') !== playPathD) btPlayPath.setAttribute('d', playPathD);
      setTextIfChanged(btTitle, card.title || (ar ? 'صوت البلوتوث' : (isRu() ? 'Bluetooth Аудио' : 'Bluetooth Audio')));
      if (btArtist) {
        var btMeta = getBluetoothInfo(false);
        var fallbackSub = (btMeta.connectedDevice && btMeta.connectedDevice.name) ? btMeta.connectedDevice.name : (ar ? 'قم بتوصيل هاتفك بالبلوتوث' : (isRu() ? 'Подключите телефон по Bluetooth' : 'Connect your phone via Bluetooth'));
        setTextIfChanged(btArtist, card.artist || fallbackSub);
      }
      if (btLbl && btArt) setImgIfChanged(btArt, btLbl, 'has-art', validArt);
      window.syncShineWaveStudioTime(card.pos || 0, card.dur || 0);
      return;
    }
    if (activeTab === 'CAR_RADIO') {
      var rPlayBtn = document.getElementById('swst-r-ctrl-play');
      if (rPlayBtn) {
        var wasPlaying = rPlayBtn.classList.contains('playing');
        if (wasPlaying !== !!card.playing) {
          rPlayBtn.classList.toggle('playing', !!card.playing);
          rPlayBtn.innerHTML = card.playing
            ? '<svg viewBox="0 0 24 24"><path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/></svg>'
            : '<svg viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg>';
          rPlayBtn.setAttribute('aria-label', playAria);
        }
      }
      return;
    }

  }

  function renderBody() {
    var body = document.getElementById('swst-body');
    if (!body) return;
    body.classList.toggle('radio-split-mode', !queueViewOpen && activeTab === 'CAR_RADIO');
    body.classList.toggle('bt-split-mode', !queueViewOpen && activeTab === 'BLUETOOTH');
    body.classList.toggle('local-split-mode', activeTab === 'LOCAL_MUSIC');
    body.classList.toggle('inet-split-mode', !queueViewOpen && activeTab === 'INTERNET_RADIO');
    body.classList.toggle('apps-split-mode', activeTab === 'EXTERNAL_APP');
    if ((activeTab !== 'CAR_RADIO' || queueViewOpen) && typeof radioDialCleanup === 'function') {
      radioDialCleanup();
      radioDialCleanup = null;
    }
    if (activeTab !== 'LOCAL_MUSIC' && typeof localSeekCleanup === 'function') {
      localSeekCleanup();
      localSeekCleanup = null;
    }
    if (activeTab !== 'EXTERNAL_APP' && typeof appsSeekCleanup === 'function') {
      appsSeekCleanup();
      appsSeekCleanup = null;
    }
    if (activeTab !== 'BLUETOOTH' && typeof btSeekCleanup === 'function') {
      btSeekCleanup();
      btSeekCleanup = null;
    }
    if (queueViewOpen && activeTab !== 'LOCAL_MUSIC' && activeTab !== 'EXTERNAL_APP') { renderQueueBody(body); return; }
    switch (activeTab) {
      case 'LOCAL_MUSIC': renderLocalBody(body); break;
      case 'BLUETOOTH': renderBluetoothBody(body); break;
      case 'CAR_RADIO': renderRadioBody(body); break;
      case 'INTERNET_RADIO': renderInternetBody(body); break;
      case 'EXTERNAL_APP': renderAppsBody(body); break;
    }
  }

  function renderQueueBody(body) {
    var items = (queueData && queueData.items) || [];
    if (!items.length) {
      body.innerHTML = '<div class="swst-empty">' + tri('قائمة التشغيل الحالية فارغة', 'Active queue is empty', 'Очередь пуста') + '</div>';
      return;
    }
    var html = '<div class="swst-section-label">' + tri('قائمة التشغيل الحالية (' + items.length + ')', 'Active Queue (' + items.length + ')', 'Текущая очередь (' + items.length + ')') + '</div>';
    items.forEach(function (t) {
      html += '<div class="swst-row' + (t.active ? ' active' : '') + '" data-qidx="' + t.index + '">' +
        '<div class="swst-row-icon">' + (t.active ? '▶' : '♪') + '</div>' +
        '<div class="swst-row-info"><div class="swst-row-title">' + escHtml(t.title) + '</div>' +
        '<div class="swst-row-sub">' + escHtml(t.artist) + '</div></div>' +
        '<div class="swst-row-badge">' + (t.durationSec > 0 ? fmtTime(t.durationSec) : '') + '</div></div>';
    });
    body.innerHTML = html;
    body.querySelectorAll('[data-qidx]').forEach(function (r) {
      r.addEventListener('click', function () {
        var idx = parseInt(r.getAttribute('data-qidx'), 10);
        if (bridge()) bridge().playShineWaveQueueIndex(idx);
        else { simDb.localIdx = idx; window.simSwitchShineWaveSource('LOCAL_MUSIC'); queueViewOpen = false; renderPlayerHeader(); renderBody(); }
      });
    });
  }

  function renderLocalBody(body) {
    if (typeof localSeekCleanup === 'function') {
      localSeekCleanup();
      localSeekCleanup = null;
    }
    var ar = isAr(), ru = isRu();
    var card = window.ShineWaveCardState || {};
    var isPlaying = !!card.playing;
    var hasArt = !!(card.albumArt && card.albumArt.length > 30);
    var d = localData || { currentFolder: '', parentFolder: '', totalTracks: 0, hasSavedQueue: false, folders: [], tracks: [] };
    var showLocSearch = localSearchOpen || !!localQuery;

    var trackTitle = card.title || (ar ? 'مشغل الصوتيات' : (ru ? 'Аудиоплеер' : 'ShineWave Audio'));
    var trackSub = card.artist || (ar ? 'فلاشة / ملفات محلية' : (ru ? 'USB и файлы' : 'USB & Local Files'));
    var posSec = card.pos || 0;
    var durSec = card.dur || 0;
    var seekPct = durSec > 0 ? Math.max(0, Math.min(100, (posSec / durSec) * 100)) : 0;
    var repMode = card.repeatMode || 'OFF';

    var eqBarsHtml = '';
    for (var bi = 0; bi < 10; bi++) {
      var dur = (0.90 + ((bi * 37) % 9) * 0.055).toFixed(2);
      var dly = (-((bi * 19) % 10) * 0.11).toFixed(2);
      eqBarsHtml += '<span class="swst-bt-eq-bar" style="animation-duration:' + dur + 's;animation-delay:' + dly + 's;"></span>';
    }

    var usbSvg = '<svg viewBox="0 0 24 24"><path d="M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z"/></svg>';

    var html =
      '<div class="swst-bt-turntable-card swst-loc-turntable-card' + (isPlaying ? ' is-playing' : '') + '" id="swst-loc-vinyl-stage">' +
        '<div class="swst-vinyl-assembly" dir="ltr">' +
          '<div class="swst-vinyl-platter">' +
            '<div class="swst-vinyl-disc">' +
              '<div class="swst-vinyl-grooves"></div>' +
              '<div class="swst-vinyl-label' + (hasArt ? ' has-art' : '') + '" id="swst-loc-vinyl-label">' +
                '<img id="swst-loc-vinyl-art" alt=""' + (hasArt ? (' data-cur-src="' + escHtml(card.albumArt) + '" src="' + escHtml(card.albumArt) + '"') : '') + '>' +
                '<div class="swst-vinyl-bt-badge">' + usbSvg + '</div>' +
              '</div>' +
              '<span class="swst-vinyl-spindle"></span>' +
            '</div>' +
          '</div>' +
          '<div class="swst-tonearm-wrap" aria-hidden="true">' +
            '<svg class="swst-tonearm-svg" viewBox="0 0 110 220">' +
              '<circle cx="78" cy="30" r="22" class="swst-arm-base"/>' +
              '<circle cx="78" cy="30" r="10" class="swst-arm-pivot"/>' +
              '<path d="M78 30 C 78 88, 68 128, 36 176" class="swst-arm-tube" fill="none" stroke-linecap="round"/>' +
              '<rect x="24" y="168" width="20" height="30" rx="5" transform="rotate(28 34 183)" class="swst-arm-headshell"/>' +
              '<circle cx="30" cy="186" r="3.5" class="swst-arm-led"/>' +
            '</svg>' +
          '</div>' +
        '</div>' +

        '<div class="swst-bt-eq-bars" aria-hidden="true">' + eqBarsHtml + '</div>' +

        '<div class="swst-bt-track-meta">' +
          '<div class="swst-bt-title" id="swst-loc-title" dir="auto">' + escHtml(trackTitle) + '</div>' +
          '<div class="swst-bt-artist" id="swst-loc-artist" dir="auto">' + escHtml(trackSub) + '</div>' +
        '</div>' +

        '<div class="swst-bt-seek-row" dir="ltr">' +
          '<span class="swst-time-txt" id="swst-loc-pos">' + fmtTime(posSec) + '</span>' +
          '<div class="swst-loc-seek-hit" id="swst-loc-seek-track"><div class="swst-bt-seek-track"><div class="swst-bt-seek-fill" id="swst-loc-seek-fill" style="transform:scaleX(' + (seekPct / 100).toFixed(4) + ');"></div></div></div>' +
          '<span class="swst-time-txt" id="swst-loc-dur">' + (durSec > 0 ? fmtTime(durSec) : '--:--') + '</span>' +
        '</div>' +

        '<div class="swst-loc-controls-row" dir="ltr">' +
          '<div class="swst-loc-ctrls-left">' +
            '<button type="button" class="swst-loc-mode-btn' + (card.shuffle ? ' shuffle-active' : '') + '" id="swst-loc-shuffle" title="' + (ar ? 'عشوائي' : (ru ? 'Случайно' : 'Shuffle')) + '">' +
              '<svg viewBox="0 0 24 24" width="20" height="20" fill="currentColor"><path d="M10.59 9.17L5.41 4 4 5.41l5.17 5.17 1.42-1.41zM14.5 4l2.04 2.04L4 18.59 5.41 20 17.96 7.46 20 9.5V4h-5.5zm.33 9.41l-1.41 1.41 3.13 3.13L14.5 20H20v-5.5l-2.04 2.04-3.13-3.13z"/></svg>' +
            '</button>' +
            '<button type="button" class="swst-loc-mode-btn' + (repMode === 'ALL' ? ' repeat-all' : (repMode === 'ONE' ? ' repeat-one' : '')) + '" id="swst-loc-repeat" title="' + (ar ? 'التكرار' : (ru ? 'Повтор' : 'Repeat')) + '">' +
              '<svg viewBox="0 0 24 24" width="20" height="20" fill="currentColor"><path d="M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z"/></svg>' +
              '<span class="swst-rep-one-tag" style="display:' + (repMode === 'ONE' ? 'inline-flex' : 'none') + ';">1</span>' +
            '</button>' +
          '</div>' +
          '<div class="swst-bt-controls">' +
            '<button type="button" class="swst-ctrl-btn swst-bt-nav" id="swst-loc-prev" title="' + (ar ? 'السابق (اضغط مطولًا للترجيع)' : (ru ? 'Назад (удерж. перемотка)' : 'Prev (hold to rewind)')) + '"><svg viewBox="0 0 24 24"><path d="M6 6h2v12H6zm3.5 6l8.5 6V6z"/></svg></button>' +
            '<button type="button" class="swst-ctrl-btn primary swst-bt-play' + (isPlaying ? ' playing' : '') + '" id="swst-loc-play" aria-label="' + (isPlaying ? (ar ? 'إيقاف' : (ru ? 'Пауза' : 'Pause')) : (ar ? 'تشغيل' : (ru ? 'Воспр.' : 'Play'))) + '"><svg viewBox="0 0 24 24"><path id="swst-loc-play-path" d="' + (isPlaying ? 'M6 19h4V5H6v14zm8-14v14h4V5h-4z' : 'M8 5v14l11-7z') + '"/></svg></button>' +
            '<button type="button" class="swst-ctrl-btn swst-bt-nav" id="swst-loc-next" title="' + (ar ? 'التالي (اضغط مطولًا للتقديم)' : (ru ? 'Далее (удерж. перемотка)' : 'Next (hold to seek)')) + '"><svg viewBox="0 0 24 24"><path d="M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"/></svg></button>' +
          '</div>' +
          '<div class="swst-loc-ctrls-right">' +
            '<button type="button" class="swst-loc-mode-btn' + (queueViewOpen ? ' queue-active' : '') + '" id="swst-loc-queue" title="' + (ar ? 'قائمة التشغيل' : (ru ? 'Очередь' : 'Queue')) + '">' +
              '<svg viewBox="0 0 24 24" width="20" height="20" fill="currentColor"><path d="M15 6H3v2h12V6zm0 4H3v2h12v-2zM3 16h8v-2H3v2zM17 6v8.18c-.31-.11-.65-.18-1-.18-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3V8h3V6h-5z"/></svg>' +
              '<span>' + (ar ? 'القائمة' : (ru ? 'Очередь' : 'Queue')) + '</span>' +
            '</button>' +
          '</div>' +
        '</div>' +
      '</div>' +
      '<div class="swst-local-lists-scroll">';

    if (queueViewOpen) {
      var qItems = (queueData && queueData.items) || [];
      if (!qItems.length) {
        html += '<div class="swst-empty">' + (ar ? 'قائمة التشغيل الحالية فارغة' : (ru ? 'Очередь пуста' : 'Active queue is empty')) + '</div>';
      } else {
        html += '<div class="swst-section-label">' + (ar ? 'قائمة التشغيل الحالية (' + qItems.length + ')' : (ru ? 'Текущая очередь (' + qItems.length + ')' : 'Active Queue (' + qItems.length + ')')) + '</div>';
        qItems.forEach(function (qt) {
          html += '<div class="swst-row' + (qt.active ? ' active' : '') + '" data-qidx="' + qt.index + '">' +
            '<div class="swst-row-icon">' + (qt.active ? '▶' : '♪') + '</div>' +
            '<div class="swst-row-info"><div class="swst-row-title" dir="auto">' + escHtml(qt.title) + '</div>' +
            '<div class="swst-row-sub" dir="auto">' + escHtml(qt.artist) + '</div></div>' +
            '<div class="swst-row-badge">' + (qt.durationSec > 0 ? fmtTime(qt.durationSec) : '') + '</div></div>';
        });
      }
    } else {
      html +=
        '<div class="swst-toolbar">' +
          '<button type="button" class="swst-search-icon-btn' + (showLocSearch ? ' active' : '') + '" id="swst-local-search-btn" title="' + tri('بحث', 'Search', 'Поиск') + '"><svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><circle cx="11" cy="11" r="7"/><line x1="20" y1="20" x2="16.2" y2="16.2"/></svg></button>' +
          (showLocSearch ? ('<input type="text" class="swst-search-input" id="swst-local-search" placeholder="' + (ar ? 'ابحث في الملفات والفلاشة...' : (ru ? 'Поиск треков и папок...' : 'Search tracks or artists...')) + '" value="' + escHtml(localQuery) + '">') : '') +
          (d.hasSavedQueue ? '<button type="button" class="swst-pill-action mint" id="swst-local-resume">▶ ' + (ar ? 'استئناف' : (ru ? 'Продолжить' : 'Resume')) + '</button>' : '') +
          '<button type="button" class="swst-pill-action" id="swst-local-rescan">' + (ar ? 'تحديث' : (ru ? 'Обновить' : 'Rescan')) + '</button>' +
        '</div>';

      if (d.currentFolder && !localQuery) {
        html += '<div class="swst-row" id="swst-local-up"><div class="swst-row-icon folder">‹</div>' +
          '<div class="swst-row-info"><div class="swst-row-title">' + (ar ? 'المجلد السابق' : (ru ? 'Назад к папке' : 'Parent Folder')) + '</div>' +
          '<div class="swst-row-sub">' + escHtml(d.currentFolderName || d.currentFolder) + '</div></div></div>';
      }

      (d.folders || []).forEach(function (f) {
        html += '<div class="swst-row" data-folder="' + escHtml(f.path) + '">' +
          '<div class="swst-row-icon folder">📁</div>' +
          '<div class="swst-row-info"><div class="swst-row-title" dir="auto">' + escHtml(f.name) + '</div>' +
          '<div class="swst-row-sub">' + escHtml(audioCount(f.count)) + '</div></div>' +
          '<div class="swst-row-badge">›</div></div>';
      });

      (d.tracks || []).forEach(function (t) {
        var curTitle = (window.ShineWaveCardState && window.ShineWaveCardState.title) || '';
        html += '<div class="swst-row' + (curTitle === t.title ? ' active' : '') + '" data-track="' + escHtml(t.id) + '">' +
          '<div class="swst-row-icon">♪</div>' +
          '<div class="swst-row-info"><div class="swst-row-title" dir="auto">' + escHtml(t.title) + '</div>' +
          '<div class="swst-row-sub" dir="auto">' + escHtml(t.artist) + '</div></div>' +
          '<div class="swst-row-badge">' + (t.durationSec > 0 ? fmtTime(t.durationSec) : '') + '</div></div>';
      });

      if ((!d.folders || !d.folders.length) && (!d.tracks || !d.tracks.length)) {
        html += '<div class="swst-empty">' + (ar ? 'جاري فحص الذاكرة والفلاشة...' : (ru ? 'Сканирование USB и памяти...' : 'Scanning internal storage & USB...')) + '</div>';
      }
    }
    html += '</div>';
    body.innerHTML = html;

    // Bind Long-Press Seek & Prev/Next/Play + Shuffle/Repeat/Queue
    var locPrev = document.getElementById('swst-loc-prev');
    var locNext = document.getElementById('swst-loc-next');
    var locPlay = document.getElementById('swst-loc-play');
    var locShuf = document.getElementById('swst-loc-shuffle');
    var locRep = document.getElementById('swst-loc-repeat');
    var locQ = document.getElementById('swst-loc-queue');

    if (typeof bindTrackBtnLongPress === 'function') {
      bindTrackBtnLongPress(locPrev, false);
      bindTrackBtnLongPress(locNext, true);
    }
    if (locPlay) locPlay.addEventListener('click', triggerStudioPlayPause);
    if (locShuf) locShuf.addEventListener('click', function () {
      var m = window.ShineWaveCardState || {};
      var b = bridge();
      if (b) b.toggleShineWaveShuffle();
      else {
        m.shuffle = !m.shuffle;
        if (window.refreshShineWaveCardUI) window.refreshShineWaveCardUI();
        renderPlayerHeader();
      }
    });
    if (locRep) locRep.addEventListener('click', function () {
      var m = window.ShineWaveCardState || {};
      var b = bridge();
      if (b) b.cycleShineWaveRepeat();
      else {
        m.repeatMode = (m.repeatMode === 'OFF') ? 'ALL' : (m.repeatMode === 'ALL' ? 'ONE' : 'OFF');
        if (window.refreshShineWaveCardUI) window.refreshShineWaveCardUI();
        renderPlayerHeader();
      }
    });
    if (locQ) locQ.addEventListener('click', function () {
      queueViewOpen = !queueViewOpen;
      if (queueViewOpen) {
        if (bridge() && bridge().requestShineWaveQueue) bridge().requestShineWaveQueue();
        else queueData = { items: simDb.localTracks.map(function (t, i) { return { index: i, id: t.id, title: t.title, artist: t.artist, durationSec: t.durationSec, active: i === simDb.localIdx }; }) };
      }
      renderPlayerHeader();
      renderBody();
    });

    // Touch / Mouse Scrubbing on Local Seekbar
    var locSeekTrack = document.getElementById('swst-loc-seek-track');
    if (locSeekTrack) {
      var locScrubbing = false;
      function calcLocRatio(ev) {
        var pt = (ev.touches && ev.touches[0]) ? ev.touches[0] : ev;
        var rect = locSeekTrack.getBoundingClientRect();
        return Math.max(0, Math.min(1, (pt.clientX - rect.left) / Math.max(1, rect.width)));
      }
      function moveLocScrub(ev) {
        if (!locScrubbing) return;
        var m = window.ShineWaveCardState || {};
        var effDur = m.dur > 0 ? m.dur : 225;
        m.pos = Math.round(calcLocRatio(ev) * effDur);
        window.syncShineWaveStudioTime(m.pos, effDur);
        if (window.refreshShineWaveCardUI) window.refreshShineWaveCardUI();
        if (ev.cancelable) ev.preventDefault();
      }
      function endLocScrub() {
        if (!locScrubbing) return;
        locScrubbing = false;
        isUserScrubbing = false;
        var m = window.ShineWaveCardState || {};
        if (bridge()) bridge().seekMediaTo(Math.round(m.pos || 0));
      }
      locSeekTrack.addEventListener('touchstart', function (ev) {
        locScrubbing = true;
        isUserScrubbing = true;
        moveLocScrub(ev);
      }, { passive: false });
      locSeekTrack.addEventListener('touchmove', moveLocScrub, { passive: false });
      locSeekTrack.addEventListener('touchend', endLocScrub);
      locSeekTrack.addEventListener('mousedown', function (ev) {
        locScrubbing = true;
        isUserScrubbing = true;
        moveLocScrub(ev);
      });
      window.addEventListener('mousemove', moveLocScrub);
      window.addEventListener('mouseup', endLocScrub);
      localSeekCleanup = function () {
        window.removeEventListener('mousemove', moveLocScrub);
        window.removeEventListener('mouseup', endLocScrub);
      };
    }

    if (queueViewOpen) {
      body.querySelectorAll('[data-qidx]').forEach(function (rEl) {
        rEl.addEventListener('click', function () {
          var idx = parseInt(rEl.getAttribute('data-qidx'), 10);
          if (bridge()) bridge().playShineWaveQueueIndex(idx);
          else {
            simDb.localIdx = idx;
            window.simSwitchShineWaveSource('LOCAL_MUSIC');
            queueViewOpen = false;
            renderPlayerHeader();
            renderBody();
          }
        });
      });
      return;
    }

    var locSearchBtn = document.getElementById('swst-local-search-btn');
    if (locSearchBtn) locSearchBtn.addEventListener('click', function () {
      localSearchOpen = !localSearchOpen;
      if (!localSearchOpen && localQuery) {
        localQuery = '';
        if (bridge()) bridge().browseShineWaveLocal(localFolder, '', false);
        else simBrowseLocal(localFolder, '');
        return;
      }
      renderBody();
      if (localSearchOpen) { var s = document.getElementById('swst-local-search'); if (s) s.focus(); }
    });
    var searchEl = document.getElementById('swst-local-search');
    if (searchEl) {
      searchEl.addEventListener('input', function () {
        localQuery = searchEl.value || '';
        if (bridge()) bridge().browseShineWaveLocal(localFolder, localQuery, false);
        else simBrowseLocal(localFolder, localQuery);
      });
      searchEl.addEventListener('blur', function () {
        if (!(searchEl.value || '').trim()) { localSearchOpen = false; setTimeout(function () { if (!localSearchOpen) renderBody(); }, 120); }
      });
    }
    var rescanBtn = document.getElementById('swst-local-rescan');
    if (rescanBtn) rescanBtn.addEventListener('click', function () {
      if (bridge()) bridge().browseShineWaveLocal(localFolder, localQuery, true);
      else simBrowseLocal(localFolder, localQuery);
    });
    var resumeBtn = document.getElementById('swst-local-resume');
    if (resumeBtn) resumeBtn.addEventListener('click', function () {
      if (bridge()) bridge().resumeShineWaveQueue('LOCAL_MUSIC');
      else window.simSwitchShineWaveSource('LOCAL_MUSIC');
    });
    var upBtn = document.getElementById('swst-local-up');
    if (upBtn) upBtn.addEventListener('click', function () {
      localFolder = d.parentFolder || '';
      if (bridge()) bridge().browseShineWaveLocal(localFolder, localQuery, false);
      else simBrowseLocal(localFolder, localQuery);
    });
    body.querySelectorAll('[data-folder]').forEach(function (row) {
      row.addEventListener('click', function () {
        localFolder = row.getAttribute('data-folder');
        if (bridge()) bridge().browseShineWaveLocal(localFolder, localQuery, false);
        else simBrowseLocal(localFolder, localQuery);
      });
    });
    body.querySelectorAll('[data-track]').forEach(function (row) {
      row.addEventListener('click', function () {
        var tid = row.getAttribute('data-track');
        if (bridge()) bridge().playShineWaveLocalTrack(localFolder, localQuery, tid);
        else {
          for (var i = 0; i < simDb.localTracks.length; i++) {
            if (simDb.localTracks[i].id === tid) { simDb.localIdx = i; break; }
          }
          window.simSwitchShineWaveSource('LOCAL_MUSIC');
          renderBody();
        }
      });
    });
  }

  function resolveBluetoothDisplayMeta(btInfo, ar, ru) {
    var dev = btInfo.connectedDevice;
    var paired = btInfo.pairedDevices || [];
    if (!dev && btInfo.connected) {
      for (var di = 0; di < paired.length; di++) {
        if (paired[di] && paired[di].connected) { dev = paired[di]; break; }
      }
    }
    var devName = (dev && dev.name)
      ? dev.name
      : (btInfo.connected
          ? (ar ? 'جهاز بلوتوث متصل' : (ru ? 'Устройство Bluetooth' : 'Bluetooth Device'))
          : (ar ? 'لا يوجد هاتف متصل' : (ru ? 'Нет подключённого устройства' : 'No Device Connected')));
    var statusText = btInfo.connected
      ? (ar ? 'متصل • صوت البلوتوث' : (ru ? 'Подключено • Bluetooth Аудио' : 'Connected • Bluetooth Audio'))
      : (btInfo.enabled
          ? (ar ? 'غير متصل — اختر جهازًا أو اقترن بهاتفك' : (ru ? 'Не подключено' : 'Disconnected — select a paired device'))
          : (ar ? 'البلوتوث متوقف' : (ru ? 'Bluetooth выключен' : 'Bluetooth Off')));
    return { dev: dev, paired: paired, devName: devName, statusText: statusText };
  }

  function buildBluetoothDevicesPanelHtml(btInfo, ar, ru) {
    var meta = resolveBluetoothDisplayMeta(btInfo, ar, ru);
    var dev = meta.dev;
    var paired = meta.paired;
    var devName = meta.devName;
    var statusText = meta.statusText;
    var btSvg = '<svg viewBox="0 0 24 24"><path d="M17.71 7.71L12 2h-1v7.59L6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 11 14.41V22h1l5.71-5.71-4.3-4.29 4.3-4.29zM13 5.83l1.88 1.88L13 9.59V5.83zm1.88 10.46L13 18.17v-3.76l1.88 1.88z"/></svg>';

    var pairedHtml = '';
    if (paired.length) {
      paired.forEach(function (d) {
        var isCon = !!d.connected;
        var pillLbl = isCon
          ? (ar ? 'متصل' : (ru ? 'Подкл.' : 'Connected'))
          : (ar ? 'اتصال' : (ru ? 'Подкл.' : 'Connect'));
        pairedHtml +=
          '<div class="swst-row swst-bt-dev-row' + (isCon ? ' active' : '') + '" data-bt-addr="' + escHtml(d.address || d.name) + '">' +
            '<div class="swst-row-icon"><svg viewBox="0 0 24 24" width="22" height="22" fill="currentColor"><path d="M17.71 7.71L12 2h-1v7.59L6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 11 14.41V22h1l5.71-5.71-4.3-4.29 4.3-4.29zM13 5.83l1.88 1.88L13 9.59V5.83zm1.88 10.46L13 18.17v-3.76l1.88 1.88z"/></svg></div>' +
            '<div class="swst-row-info">' +
              '<div class="swst-row-title" dir="auto">' + escHtml(d.name || d.address) + '</div>' +
              '<div class="swst-row-sub" dir="ltr">' + escHtml(d.address || '') + (d.battery >= 0 ? (' · ' + d.battery + '%') : '') + '</div>' +
            '</div>' +
            '<span class="swst-bt-dev-pill' + (isCon ? ' connected' : '') + '">' + pillLbl + '</span>' +
          '</div>';
      });
    } else {
      var emptyPairedMsg = bridge()
        ? (ar ? 'لا توجد أجهزة مقترنة — افتح إعدادات البلوتوث للإقران' : (ru ? 'Нет сопряжённых устройств — откройте настройки Bluetooth' : 'No paired devices — open Bluetooth settings to pair'))
        : (ar ? 'افتح التطبيق على شاشة السيارة لعرض الأجهزة المقترنة' : (ru ? 'Откройте на экране авто для просмотра устройств' : 'Open on car screen to view paired devices'));
      pairedHtml = '<div class="swst-empty-compact">' + emptyPairedMsg + '</div>';
    }

    return (
      '<div class="swst-bt-connected-card">' +
        '<div class="swst-bt-conn-icon' + (btInfo.connected ? ' online' : '') + '">' + btSvg + '</div>' +
        '<div class="swst-bt-conn-info">' +
          '<div class="swst-bt-conn-name" dir="auto">' + escHtml(devName) + '</div>' +
          '<div class="swst-bt-conn-status" dir="auto">' + escHtml(statusText) + '</div>' +
        '</div>' +
        (dev && dev.battery >= 0 ? ('<span class="swst-bt-battery-pill">🔋 ' + dev.battery + '%</span>') : '') +
        '<button type="button" class="swst-mini-btn" id="swst-bt-sys-settings" title="' + (ar ? 'إعدادات البلوتوث' : (ru ? 'Настройки Bluetooth' : 'Bluetooth Settings')) + '">⚙</button>' +
      '</div>' +

      '<div class="swst-bt-paired-section' + (btPairedOpen ? '' : ' collapsed') + '">' +
        '<button type="button" class="swst-bt-paired-hdr" id="swst-bt-paired-toggle" aria-expanded="' + (btPairedOpen ? 'true' : 'false') + '">' +
          '<span>📱 ' + (ar ? 'الأجهزة المقترنة (' + paired.length + ')' : (ru ? 'Сопряжённые устройства (' + paired.length + ')' : 'Paired Devices (' + paired.length + ')')) + '</span>' +
          '<span class="swst-bt-paired-chev">' + (btPairedOpen ? '▴' : '▾') + '</span>' +
        '</button>' +
        '<div class="swst-bt-paired-list" style="' + (btPairedOpen ? '' : 'display:none;') + '">' + pairedHtml + '</div>' +
      '</div>' +

      '<button type="button" class="swst-bt-activate-cta" id="swst-bt-activate">▶ ' + (ar ? 'تفعيل وتشغيل البلوتوث' : (ru ? 'Включить и играть BT' : 'Activate & Play BT')) + '</button>'
    );
  }

  function refreshBluetoothPanelInPlace(btInfo) {
    var ov = document.getElementById('sw-studio-overlay');
    if (!ov || !ov.classList.contains('active') || activeTab !== 'BLUETOOTH') return;
    var panel = document.getElementById('swst-bt-devices-panel');
    if (!panel) return;
    var ar = isAr(), ru = isRu();
    panel.innerHTML = buildBluetoothDevicesPanelHtml(btInfo, ar, ru);
    bindBluetoothDevicesPanelEvents(panel, ar, ru);
    lastBtPanelSig = JSON.stringify(btInfo);
    var artistEl = document.getElementById('swst-bt-artist');
    var card = window.ShineWaveCardState || {};
    if (artistEl && !card.artist) {
      artistEl.textContent = resolveBluetoothDisplayMeta(btInfo, ar, ru).devName;
    }
  }

  function bindBluetoothDevicesPanelEvents(panelEl, ar, ru) {
    if (!panelEl) return;
    var btActivate = panelEl.querySelector('#swst-bt-activate');
    var btSys = panelEl.querySelector('#swst-bt-sys-settings');
    var btPairedTog = panelEl.querySelector('#swst-bt-paired-toggle');
    if (btPairedTog) btPairedTog.addEventListener('click', function () {
      btPairedOpen = !btPairedOpen;
      var sec = panelEl.querySelector('.swst-bt-paired-section');
      var listEl = panelEl.querySelector('.swst-bt-paired-list');
      var chevEl = panelEl.querySelector('.swst-bt-paired-chev');
      if (sec) sec.classList.toggle('collapsed', !btPairedOpen);
      btPairedTog.setAttribute('aria-expanded', btPairedOpen ? 'true' : 'false');
      if (chevEl) chevEl.textContent = btPairedOpen ? '▴' : '▾';
      if (listEl) listEl.style.display = btPairedOpen ? '' : 'none';
    });
    if (btActivate) btActivate.addEventListener('click', function () {
      if (bridge()) {
        bridge().sendShineWaveCommand('source_bluetooth');
      } else {
        window.simSwitchShineWaveSource('BLUETOOTH');
        renderPlayerHeader();
        renderBody();
      }
    });
    if (btSys) btSys.addEventListener('click', function () {
      var b = bridge();
      if (b && typeof b.openConnectivitySettings === 'function') b.openConnectivitySettings('bluetooth');
      else if (window.showShineWaveStudioToast) window.showShineWaveStudioToast(ar ? 'افتح إعدادات البلوتوث على الجهاز' : (ru ? 'Откройте настройки Bluetooth' : 'Open device Bluetooth settings'));
    });

    panelEl.querySelectorAll('[data-bt-addr]').forEach(function (row) {
      row.addEventListener('click', function () {
        var addr = row.getAttribute('data-bt-addr') || '';
        var titleEl = row.querySelector('.swst-row-title');
        var label = (titleEl && titleEl.textContent) ? titleEl.textContent.trim() : addr;
        var b = bridge();
        if (b) {
          if (typeof b.connectBluetoothDevice === 'function') b.connectBluetoothDevice(addr);
          else if (typeof b.openConnectivitySettings === 'function') b.openConnectivitySettings('bluetooth');
          if (window.showShineWaveStudioToast) window.showShineWaveStudioToast((ar ? 'جاري الاتصال بـ ' : (ru ? 'Подключение к ' : 'Connecting to ')) + label);
          setTimeout(function () { if (activeTab === 'BLUETOOTH') refreshBluetoothPanelInPlace(getBluetoothInfo(true)); }, 1500);
          setTimeout(function () { if (activeTab === 'BLUETOOTH') refreshBluetoothPanelInPlace(getBluetoothInfo(true)); }, 3500);
        } else {
          if (window.showShineWaveStudioToast) window.showShineWaveStudioToast(ar ? 'افتح التطبيق على شاشة السيارة للاتصال بالجهاز' : (ru ? 'Откройте на экране авто для подключения' : 'Open on car screen to connect device'));
        }
      });
    });
  }

  window.onBluetoothDetailsPush = function (parsed) {
    try {
      var data = (typeof parsed === 'string') ? JSON.parse(parsed || '{}') : parsed;
      if (!data || typeof data !== 'object') return;
      cachedBtInfo = {
        enabled: data.enabled !== false,
        connected: !!data.connected,
        connectedDevice: data.connectedDevice || null,
        pairedDevices: Array.isArray(data.pairedDevices) ? data.pairedDevices : []
      };
      cachedBtInfoTs = Date.now();
      var sig = JSON.stringify(cachedBtInfo);
      if (sig === lastBtPanelSig) return;
      refreshBluetoothPanelInPlace(cachedBtInfo);
    } catch (e) {}
  };

  function getBluetoothInfo(forceRefresh) {
    var now = Date.now();
    if (!forceRefresh && cachedBtInfo && (now - cachedBtInfoTs) < 15000) {
      return cachedBtInfo;
    }
    var b = bridge();
    if (b && typeof b.getBluetoothDetailsJson === 'function') {
      try {
        var parsed = JSON.parse(b.getBluetoothDetailsJson() || '{}');
        cachedBtInfo = {
          enabled: parsed.enabled !== false,
          connected: !!parsed.connected,
          connectedDevice: parsed.connectedDevice || null,
          pairedDevices: Array.isArray(parsed.pairedDevices) ? parsed.pairedDevices : []
        };
        cachedBtInfoTs = now;
        return cachedBtInfo;
      } catch (e) {}
    }
    if (b) {
      var st = (window.connectivityState && window.connectivityState.bluetooth);
      cachedBtInfo = {
        enabled: true,
        connected: !!st,
        connectedDevice: null,
        pairedDevices: []
      };
      cachedBtInfoTs = now;
      return cachedBtInfo;
    }
    return simDb.bluetooth;
  }

  function renderBluetoothBody(body) {
    if (typeof btSeekCleanup === 'function') {
      btSeekCleanup();
      btSeekCleanup = null;
    }
    var ar = isAr(), ru = isRu();
    var card = window.ShineWaveCardState || {};
    var isPlaying = !!card.playing;
    var hasArt = !!(card.albumArt && card.albumArt.length > 30);
    var btInfo = getBluetoothInfo(false);
    var meta = resolveBluetoothDisplayMeta(btInfo, ar, ru);

    var trackTitle = card.title || (ar ? 'صوت البلوتوث' : (ru ? 'Bluetooth Аудио' : 'Bluetooth Audio'));
    var trackSub = card.artist || meta.devName;

    var eqBarsHtml = '';
    for (var bi = 0; bi < 10; bi++) {
      var dur = (0.90 + ((bi * 37) % 9) * 0.055).toFixed(2);
      var dly = (-((bi * 19) % 10) * 0.11).toFixed(2);
      eqBarsHtml += '<span class="swst-bt-eq-bar" style="animation-duration:' + dur + 's;animation-delay:' + dly + 's;"></span>';
    }

    var posSec = card.pos || 0;
    var durSec = card.dur || 0;
    var seekPct = durSec > 0 ? Math.max(0, Math.min(100, (posSec / durSec) * 100)) : 0;
    var canBtScrub = canScrubSeekBar('BLUETOOTH', card) && durSec > 0;

    var btSvg = '<svg viewBox="0 0 24 24"><path d="M17.71 7.71L12 2h-1v7.59L6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 11 14.41V22h1l5.71-5.71-4.3-4.29 4.3-4.29zM13 5.83l1.88 1.88L13 9.59V5.83zm1.88 10.46L13 18.17v-3.76l1.88 1.88z"/></svg>';

    body.innerHTML =
      '<div class="swst-bt-turntable-card' + (isPlaying ? ' is-playing' : '') + '" id="swst-bt-vinyl-stage">' +
        '<div class="swst-vinyl-assembly" dir="ltr">' +
          '<div class="swst-vinyl-platter">' +
            '<div class="swst-vinyl-disc">' +
              '<div class="swst-vinyl-grooves"></div>' +
              '<div class="swst-vinyl-label' + (hasArt ? ' has-art' : '') + '" id="swst-bt-vinyl-label">' +
                '<img id="swst-bt-vinyl-art" alt=""' + (hasArt ? (' data-cur-src="' + escHtml(card.albumArt) + '" src="' + escHtml(card.albumArt) + '"') : '') + '>' +
                '<div class="swst-vinyl-bt-badge">' + btSvg + '</div>' +
              '</div>' +
              '<span class="swst-vinyl-spindle"></span>' +
            '</div>' +
          '</div>' +
          '<div class="swst-tonearm-wrap" aria-hidden="true">' +
            '<svg class="swst-tonearm-svg" viewBox="0 0 110 220">' +
              '<circle cx="78" cy="30" r="22" class="swst-arm-base"/>' +
              '<circle cx="78" cy="30" r="10" class="swst-arm-pivot"/>' +
              '<path d="M78 30 C 78 88, 68 128, 36 176" class="swst-arm-tube" fill="none" stroke-linecap="round"/>' +
              '<rect x="24" y="168" width="20" height="30" rx="5" transform="rotate(28 34 183)" class="swst-arm-headshell"/>' +
              '<circle cx="30" cy="186" r="3.5" class="swst-arm-led"/>' +
            '</svg>' +
          '</div>' +
        '</div>' +

        '<div class="swst-bt-eq-bars" aria-hidden="true">' + eqBarsHtml + '</div>' +

        '<div class="swst-bt-track-meta">' +
          '<div class="swst-bt-title" id="swst-bt-title" dir="auto">' + escHtml(trackTitle) + '</div>' +
          '<div class="swst-bt-artist" id="swst-bt-artist" dir="auto">' + escHtml(trackSub) + '</div>' +
        '</div>' +

        '<div class="swst-bt-seek-row" dir="ltr">' +
          '<span class="swst-time-txt" id="swst-bt-pos">' + fmtTime(posSec) + '</span>' +
          '<div class="swst-loc-seek-hit' + (canBtScrub ? '' : ' is-readonly') + '" id="swst-bt-seek-track"><div class="swst-bt-seek-track' + (canBtScrub ? '' : ' is-readonly') + '"><div class="swst-bt-seek-fill" id="swst-bt-seek-fill" style="transform:scaleX(' + (seekPct / 100).toFixed(4) + ');"></div></div></div>' +
          '<span class="swst-time-txt" id="swst-bt-dur">' + (durSec > 0 ? fmtTime(durSec) : '--:--') + '</span>' +
        '</div>' +

        '<div class="swst-bt-controls" dir="ltr">' +
          '<button type="button" class="swst-ctrl-btn swst-bt-nav" id="swst-bt-prev" title="' + (ar ? 'السابق (اضغط مطولًا للترجيع)' : (ru ? 'Назад (удерж. перемотка)' : 'Prev (hold to rewind)')) + '"><svg viewBox="0 0 24 24"><path d="M6 6h2v12H6zm3.5 6l8.5 6V6z"/></svg></button>' +
          '<button type="button" class="swst-ctrl-btn primary swst-bt-play' + (isPlaying ? ' playing' : '') + '" id="swst-bt-play" aria-label="' + (isPlaying ? (ar ? 'إيقاف' : (ru ? 'Пауза' : 'Pause')) : (ar ? 'تشغيل' : (ru ? 'Воспр.' : 'Play'))) + '"><svg viewBox="0 0 24 24"><path id="swst-bt-play-path" d="' + (isPlaying ? 'M6 19h4V5H6v14zm8-14v14h4V5h-4z' : 'M8 5v14l11-7z') + '"/></svg></button>' +
          '<button type="button" class="swst-ctrl-btn swst-bt-nav" id="swst-bt-next" title="' + (ar ? 'التالي (اضغط مطولًا للتقديم)' : (ru ? 'Далее (удерж. перемотка)' : 'Next (hold to seek)')) + '"><svg viewBox="0 0 24 24"><path d="M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"/></svg></button>' +
        '</div>' +
      '</div>' +

      '<div class="swst-bt-devices-panel" id="swst-bt-devices-panel">' +
        buildBluetoothDevicesPanelHtml(btInfo, ar, ru) +
      '</div>';

    lastBtPanelSig = JSON.stringify(btInfo);

    var btSeekTrack = document.getElementById('swst-bt-seek-track');
    if (btSeekTrack) {
      var btScrubbing = false;
      function calcBtRatio(ev) {
        var pt = (ev.touches && ev.touches[0]) ? ev.touches[0] : ev;
        var rect = btSeekTrack.getBoundingClientRect();
        return Math.max(0, Math.min(1, (pt.clientX - rect.left) / Math.max(1, rect.width)));
      }
      function moveBtScrub(ev) {
        if (!btScrubbing) return;
        var m = window.ShineWaveCardState || {};
        var effDur = m.dur > 0 ? m.dur : 225;
        m.pos = Math.round(calcBtRatio(ev) * effDur);
        window.syncShineWaveStudioTime(m.pos, effDur);
        if (window.refreshShineWaveCardUI) window.refreshShineWaveCardUI();
        if (ev.cancelable) ev.preventDefault();
      }
      function endBtScrub() {
        if (!btScrubbing) return;
        btScrubbing = false;
        isUserScrubbing = false;
        var m = window.ShineWaveCardState || {};
        if (bridge() && canScrubSeekBar('BLUETOOTH', m)) bridge().seekMediaTo(Math.round(m.pos || 0));
      }
      btSeekTrack.addEventListener('touchstart', function (ev) {
        var m = window.ShineWaveCardState || {};
        if (!canScrubSeekBar('BLUETOOTH', m) || !(m.dur > 0)) return;
        btScrubbing = true;
        isUserScrubbing = true;
        moveBtScrub(ev);
      }, { passive: false });
      btSeekTrack.addEventListener('touchmove', moveBtScrub, { passive: false });
      btSeekTrack.addEventListener('touchend', endBtScrub);
      btSeekTrack.addEventListener('mousedown', function (ev) {
        var m = window.ShineWaveCardState || {};
        if (!canScrubSeekBar('BLUETOOTH', m) || !(m.dur > 0)) return;
        btScrubbing = true;
        isUserScrubbing = true;
        moveBtScrub(ev);
      });
      window.addEventListener('mousemove', moveBtScrub);
      window.addEventListener('mouseup', endBtScrub);
      btSeekCleanup = function () {
        window.removeEventListener('mousemove', moveBtScrub);
        window.removeEventListener('mouseup', endBtScrub);
      };
    }

    var btPrev = document.getElementById('swst-bt-prev');
    var btPlay = document.getElementById('swst-bt-play');
    var btNext = document.getElementById('swst-bt-next');
    if (btPrev) {
      if (typeof bindTrackBtnLongPress === 'function') bindTrackBtnLongPress(btPrev, false);
      else btPrev.addEventListener('click', function () {
        if (bridge()) bridge().sendShineWaveCommand('previous');
        else if (window.simStepShineWaveTrack) window.simStepShineWaveTrack(-1);
      });
    }
    if (btNext) {
      if (typeof bindTrackBtnLongPress === 'function') bindTrackBtnLongPress(btNext, true);
      else btNext.addEventListener('click', function () {
        if (bridge()) bridge().sendShineWaveCommand('next');
        else if (window.simStepShineWaveTrack) window.simStepShineWaveTrack(1);
      });
    }
    if (btPlay) btPlay.addEventListener('click', triggerStudioPlayPause);

    bindBluetoothDevicesPanelEvents(document.getElementById('swst-bt-devices-panel'), ar, ru);
  }

  var SIM_STATION_DIR = {
    'FM:87800':  { ar: 'ميكس FM', en: 'Mix FM' },
    'FM:88200':  { ar: 'راديو هيتس', en: 'Radio Hits' },
    'FM:88700':  { ar: 'راديو مصر', en: 'Radio Masr' },
    'FM:89500':  { ar: 'إذاعة الشرق الأوسط', en: 'Middle East Radio' },
    'FM:90100':  { ar: 'إذاعة القرآن الكريم', en: 'Holy Quran Radio' },
    'FM:90900':  { ar: 'الراديو 9090', en: 'Radio 9090' },
    'FM:91500':  { ar: 'إذاعة البرنامج الثقافي', en: 'Cultural Program' },
    'FM:92700':  { ar: 'ميجا FM', en: 'Mega FM' },
    'FM:93700':  { ar: 'أون سبورت FM', en: 'On Sport FM' },
    'FM:95000':  { ar: 'شعبي FM', en: 'Sha3by FM' },
    'FM:95400':  { ar: 'البرنامج الأوروبي', en: 'European Program' },
    'FM:98200':  { ar: 'إذاعة القرآن الكريم', en: 'Holy Quran Radio' },
    'FM:98800':  { ar: 'إذاعة البرنامج الموسيقي', en: 'Music Program' },
    'FM:100600': { ar: 'نجوم FM', en: 'Nogoum FM' },
    'FM:102200': { ar: 'إذاعة القاهرة الكبرى', en: 'Greater Cairo Radio' },
    'FM:104200': { ar: 'نايل FM', en: 'Nile FM' },
    'FM:105300': { ar: 'نغم FM', en: 'Nagham FM' },
    'FM:105800': { ar: 'إذاعة الأغاني', en: 'Al-Aghani Radio' },
    'FM:106300': { ar: 'إذاعة صوت العرب', en: 'Voice of the Arabs' },
    'FM:107400': { ar: 'إذاعة البرنامج العام', en: 'General Program' },
    'FM:108000': { ar: 'إذاعة الشباب والرياضة', en: 'Youth & Sports Radio' },
    'AM:621':    { ar: 'إذاعة صوت العرب', en: 'Voice of the Arabs' },
    'AM:819':    { ar: 'إذاعة البرنامج العام', en: 'General Program' },
    'AM:864':    { ar: 'إذاعة القرآن الكريم', en: 'Holy Quran Radio' },
    'AM:999':    { ar: 'إذاعة القرآن الكريم', en: 'Holy Quran Radio' },
    'AM:1071':   { ar: 'إذاعة القاهرة الكبرى', en: 'Greater Cairo Radio' }
  };
  var radioSuggestion = { key: '', band: '', freqKhz: 0, online: true, loading: false, name: '' };
  var radioSugTimer = null;

  function renderRadioSuggestionSlot() {
    var slot = document.getElementById('swst-r-suggestion-slot');
    var stRow = document.getElementById('swst-dial-station-row');
    if (!slot) return;
    var r = radioData || simDb.radio;
    var ar = isAr(), ru = isRu();
    if (!r || r.radioType === 'DAB') {
      slot.classList.add('swst-sug-hidden');
      slot.innerHTML = '';
      if (stRow) stRow.style.display = '';
      return;
    }
    var band = r.band || 'FM';
    var curKey = band + ':' + r.freqKhz;
    var curStation = (r.stations || []).filter(function (s) { return s.freq === r.freqKhz; })[0];
    var isSavedFav = !!(curStation && curStation.favorite);
    var hasReadySug = !isSavedFav && radioSuggestion.key === curKey && !radioSuggestion.loading && radioSuggestion.online && !!radioSuggestion.name;
    if (!hasReadySug) {
      slot.classList.add('swst-sug-hidden');
      slot.innerHTML = '';
      if (stRow) stRow.style.display = '';
      return;
    }
    if (stRow) stRow.style.display = 'none';
    slot.classList.remove('swst-sug-hidden');
    var saveTitle = ar ? 'اعتماد وحفظ في المفضلة' : (ru ? 'Сохранить в избранное' : 'Save to Favorites');
    slot.innerHTML =
      '<button type="button" class="swst-dial-sug-pill" id="swst-r-apply-sug" title="' + saveTitle + '">' +
        '<span class="swst-dial-sug-globe">🌐</span>' +
        '<span class="swst-dial-sug-name" dir="auto">' + escHtml(radioSuggestion.name) + '</span>' +
        '<span class="swst-dial-sug-dot">•</span>' +
        '<span class="swst-dial-sug-plus">+</span>' +
      '</button>';
    var applyBtn = document.getElementById('swst-r-apply-sug');
    if (applyBtn) {
      applyBtn.addEventListener('click', function (e) {
        if (e && e.stopPropagation) e.stopPropagation();
        saveRadioStationAsFavorite(r.freqKhz, radioSuggestion.name);
      });
    }
  }

  function requestRadioSuggestion(band, freqKhz, forceToastIfOffline) {
    if (!band || band === 'DAB' || !freqKhz) return;
    var key = band + ':' + freqKhz;
    if (!forceToastIfOffline && radioSuggestion.key === key && (radioSuggestion.loading || radioSuggestion.name)) {
      renderRadioSuggestionSlot();
      return;
    }
    radioSuggestion = { key: key, band: band, freqKhz: freqKhz, online: true, loading: true, name: '' };
    renderRadioSuggestionSlot();

    var cityHint = '';
    try { cityHint = localStorage.getItem('shine_weather') || ''; } catch (e) {}
    var b = bridge();
    if (b && typeof b.suggestShineWaveRadioName === 'function') {
      b.suggestShineWaveRadioName(freqKhz, isAr() ? 'ar' : (isRu() ? 'ru' : 'en'), cityHint);
      return;
    }
    setTimeout(function () {
      var online = (typeof navigator === 'undefined' || navigator.onLine !== false);
      var entry = online ? SIM_STATION_DIR[key] : null;
      var sugName = entry ? (isAr() ? entry.ar : entry.en) : '';
      window.onShineWaveRadioSuggestion({ band: band, freqKhz: freqKhz, online: online, suggestedName: sugName });
      if (forceToastIfOffline && !online && window.showShineWaveStudioToast) {
        window.showShineWaveStudioToast(tri('يتطلب اتصالاً بالإنترنت', 'Internet required', 'Требуется интернет'));
      }
    }, 120);
  }

  window.onShineWaveRadioSuggestion = function (data) {
    if (!data) return;
    var key = (data.band || 'FM') + ':' + (data.freqKhz || 0);
    if (radioSuggestion.key && radioSuggestion.key !== key) return;
    radioSuggestion = {
      key: key,
      band: data.band || 'FM',
      freqKhz: data.freqKhz || 0,
      online: !!data.online,
      loading: false,
      name: data.suggestedName || ''
    };
    if (radioEditorOpen && data.suggestedName) {
      var inp = document.getElementById('swst-r-name-input');
      if (inp && !inp.value.trim()) {
        inp.value = data.suggestedName;
        editingRadioName = data.suggestedName;
      }
    }
    renderRadioSuggestionSlot();
  };

  function saveRadioStationAsFavorite(freqKhz, customName) {
    var cleanName = String(customName || '').trim();
    if (!cleanName) return;
    editingRadioName = '';
    radioEditorOpen = false;
    var b = bridge();
    if (b && b.saveShineWaveRadioFavorite) {
      b.saveShineWaveRadioFavorite(freqKhz, cleanName);
    } else {
      var found = false;
      for (var i = 0; i < simDb.radio.stations.length; i++) {
        if (simDb.radio.stations[i].freq === freqKhz) {
          simDb.radio.stations[i].name = cleanName;
          simDb.radio.stations[i].favorite = true;
          found = true;
          break;
        }
      }
      if (!found) simDb.radio.stations.push({ name: cleanName, freq: freqKhz, favorite: true });
      window.simSwitchShineWaveSource('CAR_RADIO');
      renderBody();
    }
    if (window.showShineWaveStudioToast) {
      window.showShineWaveStudioToast(tri('تم الحفظ: ', 'Saved: ', 'Сохранено: ') + cleanName);
    }
  }

  var RADIO_STATUS_ENTRIES = [
    { ar: 'موالف السيارة غير متصل', en: 'Car tuner disconnected', ru: 'Автомобильный тюнер не подключён' },
    { ar: 'جاري الضبط…', en: 'Tuning…', ru: 'Настройка…' },
    { ar: 'جاري الضبط...', en: 'Tuning...', ru: 'Настройка...' },
    { ar: 'جاري البحث للأعلى…', en: 'Searching up…', ru: 'Поиск вверх…' },
    { ar: 'جاري البحث للأسفل…', en: 'Searching down…', ru: 'Поиск вниз…' },
    { ar: 'تم ضبط التردد', en: 'Frequency set', ru: 'Частота настроена' },
    { ar: 'إشارة قوية • ستيريو', en: 'Strong signal • Stereo', ru: 'Сильный сигнал • Стерео' },
    { ar: 'إشارة قوية', en: 'Strong signal', ru: 'Сильный сигнал' },
    { ar: 'محطة صالحة', en: 'Valid station', ru: 'Рабочая станция' },
    { ar: 'محطة متاحة', en: 'Available station', ru: 'Доступная станция' },
    { ar: 'تم تحسين الإشارة • ستيريو نقي', en: 'Signal improved • Pure stereo', ru: 'Сигнал улучшен • Чистое стерео' },
    { ar: 'تم تحسين وتثبيت الإشارة', en: 'Signal improved & locked', ru: 'Сигнал улучшен и зафиксирован' },
    { ar: 'تم تثبيت التردد الحالي', en: 'Current frequency locked', ru: 'Текущая частота зафиксирована' },
    { ar: 'جاري البحث التلقائي…', en: 'Auto scan…', ru: 'Автопоиск…' },
    { ar: 'جاري الاتصال بـ DAB', en: 'Connecting to DAB', ru: 'Подключение к DAB' },
    { ar: 'تم إيقاف البحث', en: 'Search stopped', ru: 'Поиск остановлен' },
    { ar: 'راديو السيارة', en: 'Car Radio', ru: 'Радио авто' },
    { ar: 'تم توجيه صوت الراديو بنجاح', en: 'Radio audio routed', ru: 'Звук радио направлен' },
    { ar: 'تم تحرير مسار صوت الراديو', en: 'Radio audio route released', ru: 'Маршрут звука радио освобождён' }
  ];

  function localizeRadioStatus(status) {
    var raw = String(status || '').trim();
    if (!raw) return '';
    for (var i = 0; i < RADIO_STATUS_ENTRIES.length; i++) {
      var item = RADIO_STATUS_ENTRIES[i];
      if (raw === item.ar) return tri(item.ar, item.en, item.ru);
    }
    return raw;
  }

  function renderRadioBody(body) {
    if (typeof radioDialCleanup === 'function') {
      radioDialCleanup();
      radioDialCleanup = null;
    }

    var ar = isAr(), ru = isRu();
    var r = radioData || simDb.radio;
    var card = window.ShineWaveCardState || {};
    var isPlaying = (card.playing !== undefined) ? !!card.playing : true;
    var isDab = r.radioType === 'DAB';
    var isAm = r.band === 'AM' && !isDab;
    var isScanning = !!r.scanning;
    var min = isAm ? 531 : 87500;
    var max = isAm ? 1629 : 108000;
    var step = isAm ? 9 : 100;
    var pct = isDab ? 0.5 : Math.max(0, Math.min(1, (r.freqKhz - min) / (max - min)));
    var arcLen = (pct * 450.3).toFixed(1) + ' 540.4';
    var rotDeg = (-150 + pct * 300).toFixed(1);

    var freqDisplay = isDab ? 'DAB+' : (isAm ? String(r.freqKhz) : (r.freqKhz / 1000).toFixed(1));
    var freqUnit = isDab ? tri('رقمي', 'Digital', 'Цифровой') : (isAm ? 'kHz' : 'MHz');
    var allStations = (r.stations || []).slice().sort(function (a, b) { return a.freq - b.freq; });
    var favs = allStations.filter(function (s) { return !!s.favorite; });
    var activeStation = allStations.filter(function (s) { return s.freq === r.freqKhz; })[0] || null;
    var hasSavedName = !!(activeStation && activeStation.name && activeStation.name.trim());
    var activeName = hasSavedName
      ? activeStation.name.trim()
      : (isDab
          ? tri('راديو رقمي DAB+', 'DAB+ Digital', 'Цифровое DAB+')
          : (isAm
              ? tri('راديو AM', 'AM Radio', 'Радио AM')
              : tri('راديو FM استيريو', 'FM Stereo', 'Радио FM стерео')));
    var isCurrentFav = !!(activeStation && activeStation.favorite);
    var editorVisible = !!(radioEditorOpen || editingRadioName);

    var ticksSvg = '';
    for (var ti = 0; ti <= 60; ti++) {
      var deg = -150 + ti * 5;
      var rad = (deg - 90) * Math.PI / 180;
      var isMajor = (ti % 5 === 0);
      var rOut = 104;
      var rIn = isMajor ? 94 : 98;
      var x1 = (120 + rIn * Math.cos(rad)).toFixed(1);
      var y1 = (120 + rIn * Math.sin(rad)).toFixed(1);
      var x2 = (120 + rOut * Math.cos(rad)).toFixed(1);
      var y2 = (120 + rOut * Math.sin(rad)).toFixed(1);
      ticksSvg += '<line class="swst-dial-tick' + (isMajor ? ' major' : '') + '" x1="' + x1 + '" y1="' + y1 + '" x2="' + x2 + '" y2="' + y2 + '"/>';
    }

    /* ---- SECTION 1: CIRCULAR ROTARY DIAL TUNER + TRANSPORT ---- */
    var html =
      '<div class="swst-rotary-card">' +
        '<div class="swst-radio-top-meta">' +
          '<div class="swst-band-pills" dir="ltr">' +
            '<button type="button" class="swst-subpill' + (!isDab && !isAm ? ' active' : '') + '" data-rband="FM">FM</button>' +
            '<button type="button" class="swst-subpill' + (!isDab && isAm ? ' active' : '') + '" data-rband="AM">AM</button>' +
            '<button type="button" class="swst-subpill' + (isDab ? ' active' : '') + '" data-rband="DAB" dir="ltr">DAB+</button>' +
          '</div>' +
          (!isDab
            ? ('<div class="swst-radio-head-tools">' +
                '<button type="button" class="swst-pill-action ' + (isScanning ? 'rose' : 'mint') + ' swst-r-tool-pill" id="swst-r-autoscan">' +
                  (isScanning ? ('⏹ ' + (ar ? 'إيقاف الفحص' : (ru ? 'Стоп' : 'Stop Scan'))) : ('⚡ ' + (ar ? 'فحص تلقائي' : (ru ? 'Автопоиск' : 'Auto Scan')))) +
                '</button>' +
                '<button type="button" class="swst-pill-action lavender swst-r-tool-pill" id="swst-r-enhance">✨ ' + (ar ? 'تحسين' : (ru ? 'Улучшить' : 'Enhance')) + '</button>' +
              '</div>')
            : '') +
        '</div>' +

        '<div class="swst-rotary-stage" dir="ltr">' +
          (!isDab
            ? '<button type="button" class="swst-tune-btn step swst-dial-step-btn" id="swst-r-step-dn" title="' + (ar ? 'تردد أقل' : (ru ? 'Шаг вниз' : 'Step Down')) + '"><span>' + (isAm ? '-9' : '-0.1') + '</span></button>'
            : '') +

          '<div class="swst-rotary-dial' + (isDab ? ' is-dab' : '') + '" id="swst-rotary-dial">' +
            '<svg class="swst-dial-svg" viewBox="0 0 240 240" aria-hidden="true">' +
              ticksSvg +
              '<circle class="swst-dial-track" cx="120" cy="120" r="86" stroke-dasharray="450.3 540.4" transform="rotate(120 120 120)"/>' +
              '<circle class="swst-dial-arc-glow" id="swst-dial-arc-glow" cx="120" cy="120" r="86" stroke-dasharray="' + arcLen + '" transform="rotate(120 120 120)"/>' +
              '<circle class="swst-dial-arc" id="swst-dial-arc" cx="120" cy="120" r="86" stroke-dasharray="' + arcLen + '" transform="rotate(120 120 120)"/>' +
              '<g class="swst-dial-needle" id="swst-dial-needle" style="transform: rotate(' + rotDeg + 'deg);">' +
                '<rect class="swst-dial-pointer" x="117.5" y="27" width="5" height="14" rx="2.5"/>' +
                '<circle class="swst-dial-knob" cx="120" cy="34" r="4.2"/>' +
              '</g>' +
            '</svg>' +
            '<div class="swst-dial-center">' +
              '<div class="swst-freq-readout"><span class="swst-freq-num">' + freqDisplay + '</span><span class="swst-freq-unit">' + freqUnit + '</span></div>' +
              '<div class="swst-dial-station-row" id="swst-dial-station-row">' +
                '<div class="swst-freq-subname' + (hasSavedName ? '' : ' is-unnamed') + '" dir="auto">' + (isCurrentFav && hasSavedName ? '★ ' : '') + escHtml(activeName) + '</div>' +
                (!isDab
                  ? '<button type="button" class="swst-dial-star-btn' + (isCurrentFav ? ' fav' : '') + (editorVisible ? ' open' : '') + '" id="swst-r-star-toggle" title="' + (ar ? 'تسمية وحفظ في المفضلة' : (ru ? 'Сохранить в избранное' : 'Name & Save Favorite')) + '">' + (isCurrentFav ? '★' : '☆') + '</button>'
                  : '') +
              '</div>' +
              (!isDab ? '<div id="swst-r-suggestion-slot" class="swst-dial-sug-slot swst-sug-hidden"></div>' : '') +
              '<div class="swst-signal-badge" dir="auto">' + escHtml(localizeRadioStatus(r.status || tri('راديو السيارة', 'Car Radio', 'Радио авто'))).replace(/\s*•\s*/g, '<br>') + '</div>' +
            '</div>' +
            (!isDab
              ? ('<span class="swst-dial-minmax min">' + (isAm ? '531' : '87.5') + '</span>' +
                 '<span class="swst-dial-minmax max">' + (isAm ? '1629' : '108.0') + '</span>')
              : '') +
          '</div>' +

          (!isDab
            ? '<button type="button" class="swst-tune-btn step swst-dial-step-btn" id="swst-r-step-up" title="' + (ar ? 'تردد أعلى' : (ru ? 'Шаг вверх' : 'Step Up')) + '"><span>' + (isAm ? '+9' : '+0.1') + '</span></button>'
            : '') +
        '</div>' +

        '<div class="swst-radio-ctrl-bar" dir="ltr">' +
          (!isDab
            ? '<button type="button" class="swst-r-seek-btn" id="swst-r-seek-dn" title="' + (ar ? 'بحث تردد أقل' : (ru ? 'Поиск вниз' : 'Seek Down')) + '"><svg viewBox="0 0 24 24"><path d="M11 18V6l-8.5 6 8.5 6zm.5-6l8.5 6V6l-8.5 6z"/></svg></button>'
            : '') +
          '<button type="button" class="swst-r-nav-btn" id="swst-r-ctrl-prev" title="' + (ar ? 'القناة السابقة في المفضلة' : (ru ? 'Пред. избранная' : 'Previous Favorite')) + '"><svg viewBox="0 0 24 24"><path d="M6 6h2v12H6zm3.5 6l8.5 6V6z"/></svg></button>' +
          '<button type="button" class="swst-r-play-btn' + (isPlaying ? ' playing' : '') + '" id="swst-r-ctrl-play" aria-label="' + (isPlaying ? (ar ? 'إيقاف' : (ru ? 'Пауза' : 'Pause')) : (ar ? 'تشغيل' : (ru ? 'Воспр.' : 'Play'))) + '">' +
            (isPlaying
              ? '<svg viewBox="0 0 24 24"><path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/></svg>'
              : '<svg viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg>') +
          '</button>' +
          '<button type="button" class="swst-r-nav-btn" id="swst-r-ctrl-next" title="' + (ar ? 'القناة التالية في المفضلة' : (ru ? 'След. избранная' : 'Next Favorite')) + '"><svg viewBox="0 0 24 24"><path d="M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"/></svg></button>' +
          (!isDab
            ? '<button type="button" class="swst-r-seek-btn" id="swst-r-seek-up" title="' + (ar ? 'بحث تردد أعلى' : (ru ? 'Поиск вверх' : 'Seek Up')) + '"><svg viewBox="0 0 24 24"><path d="M4 18l8.5-6L4 6v12zm9-12v12l8.5-6L13 6z"/></svg></button>'
            : '') +
        '</div>' +

        (!isDab
          ? ('<div class="swst-radio-editor-drawer' + (editorVisible ? ' open' : '') + '" id="swst-r-editor-drawer">' +
              '<input type="text" class="swst-search-input" id="swst-r-name-input" placeholder="' + (ar ? 'اكتب اسم القناة لحفظها...' : (ru ? 'Название станции...' : 'Channel name to save...')) + '" value="' + escHtml(editingRadioName) + '">' +
              '<button type="button" class="swst-pill-action" id="swst-r-detect-online" title="' + (ar ? 'التعرف التلقائي عبر الإنترنت' : (ru ? 'Найти онлайн' : 'Auto-detect online')) + '">🌐 ' + (ar ? 'ترشيح' : (ru ? 'Авто' : 'Auto')) + '</button>' +
              '<button type="button" class="swst-pill-action peach" id="swst-r-fav">★ ' + (ar ? 'حفظ' : (ru ? 'Сохр.' : 'Save')) + '</button>' +
              '<button type="button" class="swst-editor-close-btn" id="swst-r-editor-close" title="' + (ar ? 'إغلاق' : (ru ? 'Закрыть' : 'Close')) + '">✕</button>' +
            '</div>')
          : '') +
      '</div>' +
      '<div class="swst-radio-lists-scroll">';

    if (!isDab) {
      /* ---- SECTION 2: القنوات المفضلة ---- */
      html +=
        '<div class="swst-radio-fav-card">' +
          '<div class="swst-section-head">' +
            '<div class="swst-section-label">★ ' + (ar ? 'القنوات المفضلة (' + favs.length + ')' : (ru ? 'Избранное (' + favs.length + ')' : 'Favorite Channels (' + favs.length + ')')) + '</div>' +
            (!isCurrentFav
              ? '<button type="button" class="swst-mini-pill" id="swst-r-add-cur-fav">+ ' + (ar ? 'حفظ التردد الحالي ★' : (ru ? 'Добавить текущую ★' : 'Add Current ★')) + '</button>'
              : '') +
          '</div>';

      if (favs.length) {
        html += '<div class="swst-stations-grid swst-favs-grid">';
        favs.forEach(function (st) {
          var fText = isAm ? (st.freq + ' kHz') : ((st.freq / 1000).toFixed(1) + ' MHz');
          var rHasNm = !!(st.name && st.name.trim());
          html += '<div class="swst-row fav-card' + (st.freq === r.freqKhz ? ' active' : '') + '" data-rfreq="' + st.freq + '">' +
            (rHasNm ? renderStationAvatarHtml(st.name, '', 'sm') : '') +
            '<div class="swst-row-info"><div class="swst-row-title">' + escHtml(st.name || fText) + '</div>' +
            '<div class="swst-row-sub" dir="ltr">' + escHtml(fText) + '</div></div>' +
            '<button type="button" class="swst-edit-btn" data-redit-freq="' + st.freq + '" data-redit-name="' + escHtml(st.name) + '" title="' + (ar ? 'تعديل الاسم' : (ru ? 'Переименовать' : 'Rename')) + '">✎</button>' +
            '<button type="button" class="swst-star-btn fav" data-rfav-freq="' + st.freq + '" data-rfav-name="' + escHtml(st.name || fText) + '" title="' + (ar ? 'إزالة من المفضلة' : (ru ? 'Удалить из избранного' : 'Remove favorite')) + '">★</button>' +
          '</div>';
        });
        html += '</div>';
      } else {
        html += '<div class="swst-empty-compact">' + (ar ? 'لا توجد قنوات مفضلة بعد — اضغط ☆ بجانب اسم القناة أو أمام أي محطة بالأسفل' : (ru ? 'Пока нет избранных станций — нажмите ☆' : 'No favorite stations yet — tap ☆ beside the station name or below')) + '</div>';
      }
      html += '</div>';

      /* ---- SECTION 3: جميع القنوات المتاحة بعد الفحص ---- */
      html +=
        '<div class="swst-radio-all-card">' +
          '<div class="swst-section-label">📡 ' + (ar ? 'جميع القنوات المتاحة (' + allStations.length + ')' : (ru ? 'Доступные станции (' + allStations.length + ')' : 'Available Scanned Stations (' + allStations.length + ')')) + '</div>';
      if (allStations.length) {
        html += '<div class="swst-stations-grid">';
        allStations.forEach(function (st) {
          var fText = isAm ? (st.freq + ' kHz') : ((st.freq / 1000).toFixed(1) + ' MHz');
          var rHasNm2 = !!(st.name && st.name.trim());
          html += '<div class="swst-row' + (st.freq === r.freqKhz ? ' active' : '') + '" data-rfreq="' + st.freq + '">' +
            (rHasNm2 ? renderStationAvatarHtml(st.name, '', 'sm') : '') +
            '<div class="swst-row-info"><div class="swst-row-title">' + escHtml(st.name || fText) + '</div>' +
            '<div class="swst-row-sub" dir="ltr">' + escHtml(fText) + (st.favorite ? ' · ★' : '') + '</div></div>' +
            '<button type="button" class="swst-edit-btn" data-redit-freq="' + st.freq + '" data-redit-name="' + escHtml(st.name) + '" title="' + (ar ? 'تسمية' : (ru ? 'Переименовать' : 'Rename')) + '">✎</button>' +
            '<button type="button" class="swst-star-btn' + (st.favorite ? ' fav' : '') + '" data-rfav-freq="' + st.freq + '" data-rfav-name="' + escHtml(st.name || fText) + '" title="' + (ar ? 'مفضلة' : (ru ? 'В избранное' : 'Favorite')) + '">' + (st.favorite ? '★' : '☆') + '</button>' +
          '</div>';
        });
        html += '</div>';
      } else {
        html += '<div class="swst-empty-compact">' + (ar ? 'اضغط «⚡ فحص تلقائي» لاكتشاف القنوات المتاحة في منطقتك' : (ru ? 'Нажмите «Автопоиск» для сканирования' : 'Tap "Auto Scan" to discover available channels')) + '</div>';
      }
      html += '</div>';
    } else {
      html += '<div class="swst-section-label">' + (ar ? 'محطات الراديو الرقمي DAB+' : (ru ? 'Станции DAB+' : 'DAB+ Digital Stations')) + '</div><div class="swst-stations-grid">';
      (r.dabItems || []).forEach(function (it) {
        html += '<div class="swst-row" data-dab="' + escHtml(it.mediaId) + '"><div class="swst-row-info"><div class="swst-row-title">' + escHtml(it.title) + '</div></div></div>';
      });
      html += '</div>';
    }
    html += '</div>';

    body.innerHTML = html;

    function simSwitchBand(bnd) {
      if (bnd === 'DAB') {
        simDb.radio.radioType = 'DAB';
      } else {
        if (simDb.radio.band === 'AM') simDb.radio.lastAmFreq = simDb.radio.freqKhz;
        else simDb.radio.lastFmFreq = simDb.radio.freqKhz;
        simDb.radio.radioType = bnd;
        simDb.radio.band = bnd;
        simDb.radio.freqKhz = (bnd === 'AM') ? simDb.radio.lastAmFreq : simDb.radio.lastFmFreq;
        simDb.radio.stations = (bnd === 'AM') ? simDb.radio.amStations : simDb.radio.fmStations;
      }
      editingRadioName = '';
      radioEditorOpen = false;
      window.simSwitchShineWaveSource('CAR_RADIO');
      renderBody();
    }

    function simTune(bnd, fk) {
      if (bnd === 'DAB') { simDb.radio.radioType = 'DAB'; }
      else {
        simDb.radio.radioType = bnd;
        simDb.radio.band = bnd;
        simDb.radio.freqKhz = fk;
        if (bnd === 'AM') simDb.radio.lastAmFreq = fk;
        else simDb.radio.lastFmFreq = fk;
      }
      editingRadioName = '';
      window.simSwitchShineWaveSource('CAR_RADIO');
      renderBody();
    }

    // Transport Controls (Seek Down | Prev Fav | Play/Pause | Next Fav | Seek Up)
    var rPrev = document.getElementById('swst-r-ctrl-prev');
    var rPlay = document.getElementById('swst-r-ctrl-play');
    var rNext = document.getElementById('swst-r-ctrl-next');
    if (rPrev) rPrev.addEventListener('click', function () {
      if (bridge()) bridge().sendShineWaveCommand('previous');
      else window.simStepShineWaveTrack(-1);
    });
    if (rNext) rNext.addEventListener('click', function () {
      if (bridge()) bridge().sendShineWaveCommand('next');
      else window.simStepShineWaveTrack(1);
    });
    if (rPlay) rPlay.addEventListener('click', triggerStudioPlayPause);

    body.querySelectorAll('[data-rband]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        var bnd = btn.getAttribute('data-rband');
        editingRadioName = '';
        radioEditorOpen = false;
        if (bridge()) {
          if (typeof bridge().selectShineWaveRadioBand === 'function') bridge().selectShineWaveRadioBand(bnd);
          else bridge().tuneShineWaveRadio(bnd, bnd === 'AM' ? 999 : 100600);
        } else {
          simSwitchBand(bnd);
        }
      });
    });

    // Interactive Circular Rotary Dial Touch / Mouse / Wheel Drag
    var dialEl = document.getElementById('swst-rotary-dial');
    if (dialEl && !isDab) {
      var dragging = false;
      var dragStartFreq = r.freqKhz;
      var dragCurFreq = r.freqKhz;
      var lastAngle = 0;
      var accDeg = 0;

      function pointerCoords(ev) {
        if (ev.touches && ev.touches.length) return { x: ev.touches[0].clientX, y: ev.touches[0].clientY };
        if (ev.changedTouches && ev.changedTouches.length) return { x: ev.changedTouches[0].clientX, y: ev.changedTouches[0].clientY };
        return { x: ev.clientX, y: ev.clientY };
      }

      function angleFromEvent(ev) {
        var rect = dialEl.getBoundingClientRect();
        var pt = pointerCoords(ev);
        var cx = rect.left + rect.width * 0.5;
        var cy = rect.top + rect.height * 0.5;
        return Math.atan2(pt.y - cy, pt.x - cx) * 180 / Math.PI;
      }

      function startDialDrag(ev) {
        if (ev.target && ev.target.closest && ev.target.closest('#swst-r-star-toggle, #swst-r-apply-sug, #swst-r-suggestion-slot')) return;
        dragging = true;
        dragStartFreq = r.freqKhz;
        dragCurFreq = r.freqKhz;
        accDeg = 0;
        lastAngle = angleFromEvent(ev);
        dialEl.classList.add('is-dragging');
        if (ev.cancelable) ev.preventDefault();
      }

      function moveDialDrag(ev) {
        if (!dragging) return;
        if (ev.cancelable) ev.preventDefault();
        var curAngle = angleFromEvent(ev);
        var da = curAngle - lastAngle;
        if (da > 180) da -= 360;
        else if (da < -180) da += 360;
        lastAngle = curAngle;
        accDeg += da * 1.48;
        if (Math.abs(accDeg) >= 10) {
          var steps = accDeg > 0 ? Math.floor(accDeg / 10) : Math.ceil(accDeg / 10);
          accDeg -= steps * 10;
          var nextFreq = Math.max(min, Math.min(max, dragCurFreq + steps * step));
          if (nextFreq !== dragCurFreq) {
            dragCurFreq = nextFreq;
            updateRotaryDialVisual(dragCurFreq, r.band || 'FM');
          }
        }
      }

      function endDialDrag() {
        if (!dragging) return;
        dragging = false;
        dialEl.classList.remove('is-dragging');
        if (dragCurFreq !== dragStartFreq) {
          if (bridge()) bridge().tuneShineWaveRadio(r.band, dragCurFreq);
          else simTune(r.band, dragCurFreq);
        }
      }

      function onDialWheel(ev) {
        if (ev.cancelable) ev.preventDefault();
        var dir = (ev.deltaY < 0 || ev.deltaX > 0) ? 1 : -1;
        var delta = dir * step;
        if (bridge()) bridge().stepShineWaveRadio(delta);
        else simTune(r.band, Math.max(min, Math.min(max, r.freqKhz + delta)));
      }

      dialEl.addEventListener('touchstart', startDialDrag, { passive: false });
      dialEl.addEventListener('touchmove', moveDialDrag, { passive: false });
      dialEl.addEventListener('touchend', endDialDrag);
      dialEl.addEventListener('touchcancel', endDialDrag);
      dialEl.addEventListener('mousedown', startDialDrag);
      dialEl.addEventListener('wheel', onDialWheel, { passive: false });
      window.addEventListener('mousemove', moveDialDrag);
      window.addEventListener('mouseup', endDialDrag);

      radioDialCleanup = function () {
        window.removeEventListener('mousemove', moveDialDrag);
        window.removeEventListener('mouseup', endDialDrag);
      };
    }

    var sDn = document.getElementById('swst-r-seek-dn');
    if (sDn) sDn.addEventListener('click', function () {
      if (bridge()) bridge().seekShineWaveRadio(false);
      else simTune(r.band, Math.max(min, r.freqKhz - (isAm ? 36 : 400)));
    });
    var sUp = document.getElementById('swst-r-seek-up');
    if (sUp) sUp.addEventListener('click', function () {
      if (bridge()) bridge().seekShineWaveRadio(true);
      else simTune(r.band, Math.min(max, r.freqKhz + (isAm ? 36 : 400)));
    });
    var stDn = document.getElementById('swst-r-step-dn');
    if (stDn) stDn.addEventListener('click', function () {
      if (bridge()) bridge().stepShineWaveRadio(-step);
      else simTune(r.band, Math.max(min, r.freqKhz - step));
    });
    var stUp = document.getElementById('swst-r-step-up');
    if (stUp) stUp.addEventListener('click', function () {
      if (bridge()) bridge().stepShineWaveRadio(step);
      else simTune(r.band, Math.min(max, r.freqKhz + step));
    });
    var aScan = document.getElementById('swst-r-autoscan');
    if (aScan) aScan.addEventListener('click', function () {
      if (bridge() && bridge().startShineWaveRadioAutoScan) {
        bridge().startShineWaveRadioAutoScan();
      } else {
        simDb.radio.scanning = !simDb.radio.scanning;
        renderBody();
      }
    });
    var enhBtn = document.getElementById('swst-r-enhance');
    if (enhBtn) enhBtn.addEventListener('click', function () {
      if (bridge() && typeof bridge().enhanceShineWaveRadio === 'function') {
        bridge().enhanceShineWaveRadio();
      } else {
        simDb.radio.status = ar ? 'تم تحسين الإشارة • ستيريو نقي' : (ru ? 'Сигнал улучшен • Стерео' : 'Signal Enhanced • Clean Stereo');
        if (window.showShineWaveStudioToast) window.showShineWaveStudioToast(simDb.radio.status);
        renderBody();
      }
    });

    var starToggleBtn = document.getElementById('swst-r-star-toggle');
    if (starToggleBtn) {
      starToggleBtn.addEventListener('click', function (e) {
        e.stopPropagation();
        radioEditorOpen = !radioEditorOpen;
        if (radioEditorOpen && !editingRadioName) {
          editingRadioName = (activeStation && activeStation.name) ? activeStation.name : (radioSuggestion.name || '');
        }
        if (!radioEditorOpen) editingRadioName = '';
        renderBody();
        if (radioEditorOpen) {
          setTimeout(function () {
            var box = document.getElementById('swst-r-name-input');
            if (box) box.focus();
          }, 30);
        }
      });
    }

    var editorCloseBtn = document.getElementById('swst-r-editor-close');
    if (editorCloseBtn) {
      editorCloseBtn.addEventListener('click', function () {
        radioEditorOpen = false;
        editingRadioName = '';
        renderBody();
      });
    }

    var addCurFavBtn = document.getElementById('swst-r-add-cur-fav');
    if (addCurFavBtn) addCurFavBtn.addEventListener('click', function () {
      var preferred = (activeStation && activeStation.name) ? activeStation.name : (radioSuggestion.name || (freqDisplay + ' ' + freqUnit));
      saveRadioStationAsFavorite(r.freqKhz, preferred);
    });

    var nameInput = document.getElementById('swst-r-name-input');
    if (nameInput) nameInput.addEventListener('input', function () { editingRadioName = nameInput.value || ''; });

    var detectBtn = document.getElementById('swst-r-detect-online');
    if (detectBtn) detectBtn.addEventListener('click', function () {
      radioEditorOpen = true;
      requestRadioSuggestion(r.band || 'FM', r.freqKhz, true);
    });

    var favBtn = document.getElementById('swst-r-fav');
    if (favBtn) favBtn.addEventListener('click', function () {
      var customName = (nameInput && nameInput.value.trim()) ? nameInput.value.trim() : (radioSuggestion.name || (freqDisplay + ' ' + freqUnit));
      saveRadioStationAsFavorite(r.freqKhz, customName);
    });

    body.querySelectorAll('[data-rfreq]').forEach(function (cardEl) {
      cardEl.addEventListener('click', function (e) {
        if (e.target && (e.target.getAttribute('data-redit-freq') || e.target.getAttribute('data-rfav-freq'))) return;
        var f = parseInt(cardEl.getAttribute('data-rfreq'), 10);
        if (bridge()) bridge().tuneShineWaveRadio(r.band, f);
        else simTune(r.band, f);
      });
    });

    body.querySelectorAll('[data-rfav-freq]').forEach(function (starBtn) {
      starBtn.addEventListener('click', function (e) {
        e.stopPropagation();
        var f = parseInt(starBtn.getAttribute('data-rfav-freq'), 10);
        var nm = starBtn.getAttribute('data-rfav-name') || '';
        if (bridge() && bridge().toggleShineWaveRadioFav) {
          bridge().toggleShineWaveRadioFav(f, nm);
        } else {
          for (var i = 0; i < simDb.radio.stations.length; i++) {
            if (simDb.radio.stations[i].freq === f) {
              simDb.radio.stations[i].favorite = !simDb.radio.stations[i].favorite;
              break;
            }
          }
          renderBody();
        }
      });
    });

    body.querySelectorAll('[data-redit-freq]').forEach(function (edBtn) {
      edBtn.addEventListener('click', function (e) {
        e.stopPropagation();
        var f = parseInt(edBtn.getAttribute('data-redit-freq'), 10);
        radioEditorOpen = true;
        editingRadioName = edBtn.getAttribute('data-redit-name') || '';
        if (bridge()) bridge().tuneShineWaveRadio(r.band, f);
        else simTune(r.band, f);
        setTimeout(function () {
          var box = document.getElementById('swst-r-name-input');
          if (box) { box.value = editingRadioName; box.focus(); }
        }, 40);
      });
    });

    body.querySelectorAll('[data-dab]').forEach(function (cardEl) {
      cardEl.addEventListener('click', function () {
        if (bridge()) bridge().playShineWaveDab(cardEl.getAttribute('data-dab'));
        else window.simSwitchShineWaveSource('CAR_RADIO');
      });
    });

    if (!isDab) {
      var queuedLogos = {};
      var fetchCount = 0;
      allStations.forEach(function (st) {
        if (fetchCount >= 10 || !st.name || !st.name.trim()) return;
        var nk = normalizeLogoKey(st.name);
        if (!nk || queuedLogos[nk] || getCachedStationLogo(st.name, '')) return;
        queuedLogos[nk] = true;
        fetchCount++;
        fetchStationLogo(st.name);
      });
      if (radioSugTimer) clearTimeout(radioSugTimer);
      radioSugTimer = setTimeout(function () {
        requestRadioSuggestion(r.band || 'FM', r.freqKhz, false);
      }, 180);
    }
  }

  function renderInternetBody(body) {
    var ar = isAr(), ru = isRu();
    var card = window.ShineWaveCardState || {};
    var isPlaying = !!card.playing;
    var list = (internetData && internetData.stations) || [];

    var curStation = null;
    if (card.title) {
      for (var si = 0; si < list.length; si++) {
        if (list[si] && list[si].name === card.title) { curStation = list[si]; break; }
      }
    }
    if (!curStation && !bridge() && card.title) {
      for (var sj = 0; sj < simDb.internet.length; sj++) {
        if (simDb.internet[sj].name === card.title) { curStation = simDb.internet[sj]; break; }
      }
    }

    var stationName = card.title || (curStation && curStation.name) || (ar ? 'راديو الإنترنت' : (ru ? 'Онлайн радио' : 'Internet Radio'));
    var artistText = String(card.artist || '').trim();
    var artistIsDefault = !artistText || artistText === 'Internet Radio' || artistText === 'راديو الإنترنت' || artistText === 'Онлайн радио';
    var stationSub = (curStation && curStation.country)
      ? (curStation.country + (artistIsDefault ? tri(' • بث مباشر', ' • Internet Radio', ' • Онлайн') : (' · ' + artistText)))
      : (artistText || tri('بث إذاعي مباشر عبر الإنترنت', 'Global Live Audio Stream', 'Прямой интернет-эфир'));
    var bitrateVal = (curStation && curStation.bitrate) ? Number(curStation.bitrate) : (card.bitrate ? Number(card.bitrate) : 0);
    var isCurFav = !!(curStation && curStation.favorite);
    var hubKey = normalizeLogoKey(stationName);
    var hubArt = (card.albumArt && card.albumArt.length > 30) ? card.albumArt : getCachedStationLogo(stationName, curStation && curStation.favicon);
    var hasArt = !!hubArt;

    var leftFilters = [
      { id: 'popular', en: 'Popular', ar: 'شائعة', ru: 'Популярные' },
      { id: 'arabic',  en: 'Arabic',  ar: 'عربية', ru: 'Арабские' },
      { id: 'quran',   en: 'Quran',   ar: 'قرآن',  ru: 'Коран' }
    ];
    var rightFilters = [
      { id: 'news',    en: 'News',    ar: 'أخبار', ru: 'Новости' },
      { id: 'chill',   en: 'Chill',   ar: 'هادئة', ru: 'Чилл' },
      { id: 'sports',  en: 'Sports',  ar: 'رياضة', ru: 'Спорт' }
    ];
    var filterBarActive = (internetTab === 'popular' || internetTab === 'arabic');

    function renderQuickCol(items, side) {
      return '<div class="swst-inet-side-filters ' + side + '">' +
        items.map(function (qf) {
          var act = filterBarActive && inetQuickFilter === qf.id;
          var lbl = ar ? qf.ar : (ru ? qf.ru : qf.en);
          return '<button type="button" class="swst-inet-qpill' + (act ? ' active' : '') + '" data-iquick="' + qf.id + '">' + lbl + '</button>';
        }).join('') +
      '</div>';
    }

    var eqBarsHtml = '';
    for (var bi = 0; bi < 10; bi++) {
      var dur = (0.90 + ((bi * 37) % 9) * 0.055).toFixed(2);
      var dly = (-((bi * 19) % 10) * 0.11).toFixed(2);
      eqBarsHtml += '<span class="swst-bt-eq-bar" style="animation-duration:' + dur + 's;animation-delay:' + dly + 's;"></span>';
    }

    var globeSvg = '<svg viewBox="0 0 24 24"><path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1 17.93c-3.95-.49-7-3.85-7-7.93 0-.62.08-1.21.21-1.79L9 15v1c0 1.1.9 2 2 2v1.93zm6.9-2.54c-.26-.81-1-1.39-1.9-1.39h-1v-3c0-.55-.45-1-1-1H8v-2h2c.55 0 1-.45 1-1V7h2c1.1 0 2-.9 2-2v-.41c2.93 1.19 5 4.06 5 7.41 0 2.08-.8 3.97-2.1 5.39z"/></svg>';

    var html =
      '<div class="swst-bt-turntable-card swst-inet-live-card' + (isPlaying ? ' is-playing' : '') + '" id="swst-inet-live-stage">' +
        '<div class="swst-inet-hub-row" dir="ltr">' +
          renderQuickCol(leftFilters, 'left') +
          '<div class="swst-inet-ring-wrap">' +
            '<div class="swst-inet-ring-outer"></div>' +
            '<div class="swst-inet-hub-core' + (hasArt ? ' has-art' : '') + '" id="swst-inet-hub-core" data-logo-key="' + escHtml(hubKey) + '">' +
              '<img id="swst-inet-art" alt=""' + (hasArt ? (' data-src-url="' + escHtml(hubArt) + '" src="' + escHtml(hubArt) + '"') : '') + ' onerror="window.__swstLogoErr(this)">' +
              '<div class="swst-inet-globe-badge">' + globeSvg + '</div>' +
            '</div>' +
          '</div>' +
          renderQuickCol(rightFilters, 'right') +
        '</div>' +

        '<div class="swst-inet-live-pill" dir="ltr">' +
          '<span class="swst-live-dot"></span>' +
          '<span>' + (ar ? 'بث مباشر • LIVE' : (ru ? 'ЭФИР • LIVE' : 'LIVE STREAM')) + '</span>' +
          (bitrateVal > 0 ? ('<span class="swst-inet-kbps">· ' + bitrateVal + ' kbps</span>') : '') +
        '</div>' +

        '<div class="swst-bt-track-meta">' +
          '<div class="swst-bt-title" id="swst-inet-title" dir="auto">' + escHtml(stationName) + '</div>' +
          '<div class="swst-bt-artist" id="swst-inet-sub" dir="auto">' + escHtml(stationSub) + '</div>' +
        '</div>' +

        '<div class="swst-bt-eq-bars" aria-hidden="true">' + eqBarsHtml + '</div>' +

        '<div class="swst-inet-controls-row" dir="ltr">' +
          '<div class="swst-inet-ctrls-left">' +
            '<button type="button" class="swst-loc-mode-btn' + (internetTab === 'custom' ? ' queue-active' : '') + '" data-itab="custom" title="' + (ar ? 'إضافة محطة' : (ru ? 'Свой URL' : 'Add Custom URL')) + '">' +
              '<span>+ ' + (ar ? 'رابط' : (ru ? 'URL' : 'URL')) + '</span>' +
            '</button>' +
          '</div>' +
          '<div class="swst-bt-controls">' +
            '<button type="button" class="swst-ctrl-btn swst-bt-nav" id="swst-inet-prev" title="' + (ar ? 'المحطة السابقة' : (ru ? 'Пред. станция' : 'Previous Station')) + '"><svg viewBox="0 0 24 24"><path d="M6 6h2v12H6zm3.5 6l8.5 6V6z"/></svg></button>' +
            '<button type="button" class="swst-ctrl-btn primary swst-bt-play' + (isPlaying ? ' playing' : '') + '" id="swst-inet-play" aria-label="' + (isPlaying ? (ar ? 'إيقاف' : (ru ? 'Пауза' : 'Pause')) : (ar ? 'تشغيل' : (ru ? 'Воспр.' : 'Play'))) + '"><svg viewBox="0 0 24 24"><path id="swst-inet-play-path" d="' + (isPlaying ? 'M6 19h4V5H6v14zm8-14v14h4V5h-4z' : 'M8 5v14l11-7z') + '"/></svg></button>' +
            '<button type="button" class="swst-ctrl-btn swst-bt-nav" id="swst-inet-next" title="' + (ar ? 'المحطة التالية' : (ru ? 'След. станция' : 'Next Station')) + '"><svg viewBox="0 0 24 24"><path d="M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"/></svg></button>' +
          '</div>' +
          '<div class="swst-inet-ctrls-right">' +
            '<button type="button" class="swst-loc-mode-btn swst-inet-fav-btn' + (isCurFav ? ' fav' : '') + '" id="swst-inet-cur-fav" title="' + (ar ? 'إضافة/إزالة من المفضلة' : (ru ? 'В избранное' : 'Toggle Favorite')) + '">' +
              '<span>' + (isCurFav ? '★' : '☆') + ' ' + (ar ? 'المفضلة' : (ru ? 'Избр.' : 'Favorite')) + '</span>' +
            '</button>' +
          '</div>' +
        '</div>' +
      '</div>';

    var canInetSearch = (internetTab === 'popular' || internetTab === 'arabic');
    var showInetSearch = canInetSearch && (inetSearchOpen || !!internetQuery);

    html +=
      '<div class="swst-inet-bottom-panel">' +
        '<div class="swst-inet-subbar">' +
          '<button type="button" class="swst-subpill' + (internetTab === 'favorites' ? ' active' : '') + '" data-itab="favorites">' + (ar ? 'المفضلة ★' : (ru ? 'Избранное ★' : 'Favorites ★')) + '</button>' +
          '<button type="button" class="swst-subpill' + (internetTab === 'recent' ? ' active' : '') + '" data-itab="recent">' + (ar ? 'الأخيرة' : (ru ? 'Недавние' : 'Recent')) + '</button>' +
          (canInetSearch ? '<button type="button" class="swst-search-icon-btn' + (showInetSearch ? ' active' : '') + '" id="swst-inet-search-toggle" title="' + tri('بحث', 'Search', 'Поиск') + '"><svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><circle cx="11" cy="11" r="7"/><line x1="20" y1="20" x2="16.2" y2="16.2"/></svg></button>' : '') +
        '</div>';

    if (internetTab === 'custom') {
      html +=
        '<div class="swst-toolbar">' +
          '<input type="text" class="swst-search-input" id="swst-c-name" placeholder="' + (ar ? 'اسم المحطة' : (ru ? 'Название станции' : 'Station Name')) + '">' +
          '<input type="text" class="swst-search-input" id="swst-c-url" placeholder="' + (ar ? 'رابط البث http://...' : (ru ? 'URL потока http://...' : 'Stream URL http://...')) + '">' +
          '<button type="button" class="swst-pill-action peach" id="swst-c-add">' + (ar ? 'حفظ' : (ru ? 'Добавить' : 'Add')) + '</button>' +
        '</div>';
    } else if (showInetSearch) {
      html +=
        '<div class="swst-toolbar">' +
          '<input type="text" class="swst-search-input" id="swst-inet-search" placeholder="' + (ar ? 'ابحث باسم الإذاعة...' : (ru ? 'Поиск станции...' : 'Search station name...')) + '" value="' + escHtml(internetQuery) + '">' +
          '<button type="button" class="swst-pill-action peach" id="swst-inet-go">' + (ar ? 'بحث' : (ru ? 'Поиск' : 'Search')) + '</button>' +
        '</div>';
    }

    html += '<div class="swst-inet-lists-scroll">';
    if (!list.length) {
      html += '<div class="swst-empty">' + (ar ? 'لا توجد محطات في هذا القسم حالياً' : (ru ? 'Станции не найдены' : 'No stations found')) + '</div>';
    } else {
      list.forEach(function (st, idx) {
        var isActiveRow = !!(card.title && st.name === card.title);
        html += '<div class="swst-row' + (isActiveRow ? ' active' : '') + '" data-ist="' + idx + '">' +
          renderStationAvatarHtml(st.name, st.favicon || '', '') +
          '<div class="swst-row-info"><div class="swst-row-title" dir="auto">' + escHtml(st.name) + '</div>' +
          '<div class="swst-row-sub" dir="ltr">' + escHtml(st.country || 'Internet Radio') + (st.bitrate ? (' · ' + st.bitrate + ' kbps') : '') + '</div></div>' +
          '<button type="button" class="swst-star-btn' + (st.favorite ? ' fav' : '') + '" data-ifav="' + idx + '">' + (st.favorite ? '★' : '☆') + '</button></div>';
      });
    }
    html += '</div></div>';
    body.innerHTML = html;

    // Auto-fetch missing station logos cleanly in background (cached in localStorage)
    if (!hubArt && curStation && curStation.name) {
      fetchStationLogo(curStation.name);
    } else if (!hubArt && card.title) {
      fetchStationLogo(card.title);
    }
    var inetSeen = {};
    var inetFetched = 0;
    list.forEach(function (st) {
      if (inetFetched >= 12 || !st || !st.name) return;
      var nk = normalizeLogoKey(st.name);
      if (!nk || inetSeen[nk] || getCachedStationLogo(st.name, st.favicon || '')) return;
      inetSeen[nk] = true;
      inetFetched++;
      fetchStationLogo(st.name);
    });

    // Quick Filter Pills
    body.querySelectorAll('[data-iquick]').forEach(function (qBtn) {
      qBtn.addEventListener('click', function () {
        var qid = qBtn.getAttribute('data-iquick');
        inetQuickFilter = qid;
        if (qid === 'popular' || qid === 'arabic') {
          internetTab = qid;
          internetQuery = '';
        } else {
          internetTab = 'popular';
          internetQuery = qid;
        }
        loadTabData('INTERNET_RADIO');
      });
    });

    // Main Transport Controls
    var iPrev = document.getElementById('swst-inet-prev');
    var iPlay = document.getElementById('swst-inet-play');
    var iNext = document.getElementById('swst-inet-next');
    var iCurFav = document.getElementById('swst-inet-cur-fav');

    function simStepInet(dir) {
      var pool = list.length ? list : simDb.internet;
      if (!pool.length) return;
      var curIdx = -1;
      for (var k = 0; k < pool.length; k++) {
        if (pool[k].name === card.title) { curIdx = k; break; }
      }
      var nextIdx = (curIdx < 0) ? 0 : ((curIdx + dir + pool.length) % pool.length);
      var nxt = pool[nextIdx];
      window.ShineWaveCardState.title = nxt.name;
      window.ShineWaveCardState.artist = 'Internet Radio';
      window.ShineWaveCardState.playing = true;
      if (window.refreshShineWaveCardUI) window.refreshShineWaveCardUI();
      renderPlayerHeader();
      renderBody();
    }

    if (iPrev) iPrev.addEventListener('click', function () {
      if (bridge()) bridge().sendShineWaveCommand('previous');
      else simStepInet(-1);
    });
    if (iNext) iNext.addEventListener('click', function () {
      if (bridge()) bridge().sendShineWaveCommand('next');
      else simStepInet(1);
    });
    if (iPlay) iPlay.addEventListener('click', triggerStudioPlayPause);
    if (iCurFav) iCurFav.addEventListener('click', function () {
      var target = curStation || (list.length ? list[0] : null);
      if (!target) return;
      if (bridge()) bridge().toggleShineWaveInternetFav(target.uuid, target.name, target.url, target.country, internetTab, internetQuery);
      else {
        target.favorite = !target.favorite;
        loadTabData('INTERNET_RADIO');
      }
    });

    body.querySelectorAll('[data-itab]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        internetTab = btn.getAttribute('data-itab');
        loadTabData('INTERNET_RADIO');
      });
    });
    var inetSearchTog = document.getElementById('swst-inet-search-toggle');
    if (inetSearchTog) inetSearchTog.addEventListener('click', function () {
      inetSearchOpen = !inetSearchOpen;
      if (!inetSearchOpen && internetQuery) {
        internetQuery = '';
        loadTabData('INTERNET_RADIO');
        return;
      }
      renderBody();
      if (inetSearchOpen) { var box = document.getElementById('swst-inet-search'); if (box) box.focus(); }
    });
    var inetBox = document.getElementById('swst-inet-search');
    if (inetBox) {
      inetBox.addEventListener('blur', function () {
        if (!(inetBox.value || '').trim()) { inetSearchOpen = false; setTimeout(function () { if (!inetSearchOpen) renderBody(); }, 150); }
      });
      inetBox.addEventListener('keydown', function (ev) {
        if (ev.key === 'Enter') { internetQuery = inetBox.value || ''; loadTabData('INTERNET_RADIO'); }
      });
    }
    var searchGo = document.getElementById('swst-inet-go');
    if (searchGo) searchGo.addEventListener('click', function () {
      var box = document.getElementById('swst-inet-search');
      internetQuery = box ? box.value : '';
      loadTabData('INTERNET_RADIO');
    });
    var cAdd = document.getElementById('swst-c-add');
    if (cAdd) cAdd.addEventListener('click', function () {
      var n = (document.getElementById('swst-c-name') || {}).value || '';
      var u = (document.getElementById('swst-c-url') || {}).value || '';
      if (!n || !u) return;
      if (bridge()) bridge().addShineWaveCustomStation(n, u);
      else { simDb.internet.unshift({ uuid: 'c_' + Date.now(), name: n, url: u, country: 'CUSTOM', bitrate: 128, tags: 'popular,arabic', favorite: true }); loadTabData('INTERNET_RADIO'); }
    });
    body.querySelectorAll('[data-ist]').forEach(function (row) {
      row.addEventListener('click', function (e) {
        if (e.target && e.target.getAttribute('data-ifav') !== null) return;
        var st = list[parseInt(row.getAttribute('data-ist'), 10)];
        if (!st) return;
        if (bridge()) bridge().playShineWaveInternetStation(st.uuid, st.name, st.url, st.country);
        else {
          window.ShineWaveCardState.title = st.name;
          window.ShineWaveCardState.artist = 'Internet Radio';
          window.ShineWaveCardState.playing = true;
          window.refreshShineWaveCardUI();
          renderPlayerHeader();
          renderBody();
        }
      });
    });
    body.querySelectorAll('[data-ifav]').forEach(function (star) {
      star.addEventListener('click', function (e) {
        e.stopPropagation();
        var st = list[parseInt(star.getAttribute('data-ifav'), 10)];
        if (!st) return;
        if (bridge()) bridge().toggleShineWaveInternetFav(st.uuid, st.name, st.url, st.country, internetTab, internetQuery);
        else { st.favorite = !st.favorite; loadTabData('INTERNET_RADIO'); }
      });
    });
  }

  function renderAppsBody(body) {
    if (typeof appsSeekCleanup === 'function') {
      appsSeekCleanup();
      appsSeekCleanup = null;
    }
    var ar = isAr(), ru = isRu();
    var card = window.ShineWaveCardState || {};
    var isPlaying = !!card.playing;
    var hasArt = !!(card.albumArt && card.albumArt.length > 30);
    var repMode = card.repeatMode || 'OFF';
    var posSec = card.pos || 0;
    var durSec = card.dur || 0;
    var seekRatio = durSec > 0 ? Math.max(0, Math.min(1, posSec / durSec)) : 0;
    var allApps = (appsData && appsData.apps) || simDb.apps || [];

    var activeApp = null;
    for (var ai = 0; ai < allApps.length; ai++) {
      if (allApps[ai] && allApps[ai].selected) { activeApp = allApps[ai]; break; }
    }
    if (!activeApp && allApps.length) activeApp = allApps[0];

    var activeAppLabel = (activeApp && activeApp.label) ? activeApp.label : (ar ? 'تطبيق الميديا' : (ru ? 'Медиа' : 'Media App'));
    var sourceBadgeText = activeAppLabel + ' • ' + (ar ? 'مصدر التشغيل النشط' : (ru ? 'Активный источник' : 'Active Media Source'));
    var trackTitle = card.title || (activeAppLabel + ' — ' + (ar ? 'جاهز للتشغيل' : (ru ? 'Готово' : 'Ready')));
    var trackArtist = card.artist || activeAppLabel;

    var q = appsQuery.trim().toLowerCase();
    var visibleApps = allApps.filter(function (a) {
      if (!q) return true;
      return (a.label && a.label.toLowerCase().indexOf(q) >= 0) ||
             (a.pkg && a.pkg.toLowerCase().indexOf(q) >= 0);
    });

    var eqBarsHtml = '';
    for (var bi = 0; bi < 10; bi++) {
      var dur = (0.90 + ((bi * 37) % 9) * 0.055).toFixed(2);
      var dly = (-((bi * 19) % 10) * 0.11).toFixed(2);
      eqBarsHtml += '<span class="swst-bt-eq-bar" style="animation-duration:' + dur + 's;animation-delay:' + dly + 's;"></span>';
    }

    var fallbackMusicSvg = '<svg viewBox="0 0 24 24"><path d="M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z"/></svg>';
    var isQueueActive = (appsViewMode === 'queue');
    if (isQueueActive && !queueData && !bridge()) {
      queueData = { items: simDb.localTracks.map(function (t, i) { return { index: i, id: t.id, title: t.title, artist: t.artist, durationSec: t.durationSec, active: i === simDb.localIdx }; }) };
    }

    var html =
      '<div class="swst-bt-turntable-card swst-apps-stage-card' + (isPlaying ? ' is-playing' : '') + '" id="swst-apps-stage">' +
        '<div class="swst-inet-ring-wrap">' +
          '<div class="swst-inet-ring-outer"></div>' +
          '<div class="swst-inet-pulse-ring"></div>' +
          '<div class="swst-inet-hub-core swst-apps-hub-core' + (hasArt ? ' has-art' : '') + '" id="swst-apps-hub-core" role="button" tabindex="0" title="' + escHtml((ar ? 'فتح ' : (ru ? 'Открыть ' : 'Open ')) + activeAppLabel) + '">' +
            '<img class="swst-apps-album-art" id="swst-apps-art" alt=""' + (hasArt ? (' data-cur-src="' + escHtml(card.albumArt) + '" src="' + escHtml(card.albumArt) + '"') : '') + '>' +
            '<div class="swst-apps-hub-fallback">' +
              ((activeApp && activeApp.icon)
                ? ('<img class="swst-apps-hub-img" src="' + activeApp.icon + '" alt="">')
                : ('<div class="swst-inet-globe-badge">' + fallbackMusicSvg + '</div>')) +
            '</div>' +
          '</div>' +
        '</div>' +

        '<div class="swst-apps-source-pill" dir="auto">' + escHtml(sourceBadgeText) + '</div>' +

        '<div class="swst-bt-track-meta">' +
          '<div class="swst-bt-title" id="swst-apps-title" dir="auto">' + escHtml(trackTitle) + '</div>' +
          '<div class="swst-bt-artist" id="swst-apps-artist" dir="auto">' + escHtml(trackArtist) + '</div>' +
        '</div>' +

        '<div class="swst-bt-eq-bars compact" aria-hidden="true">' + eqBarsHtml + '</div>' +

        '<div class="swst-bt-seek-row" dir="ltr">' +
          '<span class="swst-time-txt" id="swst-apps-pos">' + fmtTime(posSec) + '</span>' +
          '<div class="swst-loc-seek-hit" id="swst-apps-seek-track"><div class="swst-bt-seek-track"><div class="swst-bt-seek-fill" id="swst-apps-seek-fill" style="transform:scaleX(' + seekRatio.toFixed(4) + ');"></div></div></div>' +
          '<span class="swst-time-txt" id="swst-apps-dur">' + (durSec > 0 ? fmtTime(durSec) : '--:--') + '</span>' +
        '</div>' +

        '<div class="swst-loc-controls-row" dir="ltr">' +
          '<div class="swst-loc-ctrls-left">' +
            '<button type="button" class="swst-loc-mode-btn' + (card.shuffle ? ' shuffle-active' : '') + '" id="swst-apps-shuffle" title="' + (ar ? 'عشوائي' : (ru ? 'Случайно' : 'Shuffle')) + '">' +
              '<svg viewBox="0 0 24 24" width="20" height="20" fill="currentColor"><path d="M10.59 9.17L5.41 4 4 5.41l5.17 5.17 1.42-1.41zM14.5 4l2.04 2.04L4 18.59 5.41 20 17.96 7.46 20 9.5V4h-5.5zm.33 9.41l-1.41 1.41 3.13 3.13L14.5 20H20v-5.5l-2.04 2.04-3.13-3.13z"/></svg>' +
            '</button>' +
            '<button type="button" class="swst-loc-mode-btn' + (repMode === 'ALL' ? ' repeat-all' : (repMode === 'ONE' ? ' repeat-one' : '')) + '" id="swst-apps-repeat" title="' + (ar ? 'التكرار' : (ru ? 'Повтор' : 'Repeat')) + '">' +
              '<svg viewBox="0 0 24 24" width="20" height="20" fill="currentColor"><path d="M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z"/></svg>' +
              '<span class="swst-rep-one-tag" style="display:' + (repMode === 'ONE' ? 'inline-flex' : 'none') + ';">1</span>' +
            '</button>' +
          '</div>' +
          '<div class="swst-bt-controls">' +
            '<button type="button" class="swst-ctrl-btn swst-bt-nav" id="swst-apps-prev" title="' + (ar ? 'السابق (اضغط مطولًا للترجيع)' : (ru ? 'Назад (удерж. перемотка)' : 'Prev (hold to rewind)')) + '"><svg viewBox="0 0 24 24"><path d="M6 6h2v12H6zm3.5 6l8.5 6V6z"/></svg></button>' +
            '<button type="button" class="swst-ctrl-btn primary swst-bt-play' + (isPlaying ? ' playing' : '') + '" id="swst-apps-play" aria-label="' + (isPlaying ? (ar ? 'إيقاف' : (ru ? 'Пауза' : 'Pause')) : (ar ? 'تشغيل' : (ru ? 'Воспр.' : 'Play'))) + '"><svg viewBox="0 0 24 24"><path id="swst-apps-play-path" d="' + (isPlaying ? 'M6 19h4V5H6v14zm8-14v14h4V5h-4z' : 'M8 5v14l11-7z') + '"/></svg></button>' +
            '<button type="button" class="swst-ctrl-btn swst-bt-nav" id="swst-apps-next" title="' + (ar ? 'التالي (اضغط مطولًا للتقديم)' : (ru ? 'Далее (удерж. перемотка)' : 'Next (hold to seek)')) + '"><svg viewBox="0 0 24 24"><path d="M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"/></svg></button>' +
          '</div>' +
          '<div class="swst-loc-ctrls-right">' +
            '<button type="button" class="swst-loc-mode-btn' + (isQueueActive ? ' queue-active' : '') + '" id="swst-apps-queue" title="' + (ar ? 'قائمة التشغيل' : (ru ? 'Очередь' : 'Queue')) + '">' +
              '<svg viewBox="0 0 24 24" width="20" height="20" fill="currentColor"><path d="M15 6H3v2h12V6zm0 4H3v2h12v-2zM3 16h8v-2H3v2zM17 6v8.18c-.31-.11-.65-.18-1-.18-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3V8h3V6h-5z"/></svg>' +
              '<span>' + (ar ? 'القائمة' : (ru ? 'Очередь' : 'Queue')) + '</span>' +
            '</button>' +
          '</div>' +
        '</div>' +
      '</div>';

    var showAppsSearch = appsSearchOpen || !!appsQuery;
    html += '<div class="swst-apps-bottom-panel">';
    if (isQueueActive) {
      var qItems = (queueData && (!queueData.source || queueData.source === 'EXTERNAL_APP') && queueData.items) || [];
      html +=
        '<div class="swst-apps-subbar">' +
          '<div class="swst-section-label">🎶 ' + (ar ? 'قائمة التشغيل الحالية (' + qItems.length + ')' : (ru ? 'Текущая очередь (' + qItems.length + ')' : 'Active Queue (' + qItems.length + ')')) + '</div>' +
          '<button type="button" class="swst-mini-btn swst-apps-switch-btn" id="swst-apps-queue-back">‹ ' + (ar ? 'التطبيقات' : (ru ? 'Приложения' : 'Apps')) + '</button>' +
        '</div>' +
        '<div class="swst-apps-lists-scroll">';
      if (!qItems.length) {
        html += '<div class="swst-empty">' + (ar ? 'قائمة التشغيل الحالية فارغة' : (ru ? 'Очередь пуста' : 'Active queue is empty')) + '</div>';
      } else {
        qItems.forEach(function (qt) {
          html += '<div class="swst-row' + (qt.active ? ' active' : '') + '" data-qidx="' + qt.index + '">' +
            '<div class="swst-row-icon">' + (qt.active ? '▶' : '♪') + '</div>' +
            '<div class="swst-row-info"><div class="swst-row-title" dir="auto">' + escHtml(qt.title) + '</div>' +
            '<div class="swst-row-sub" dir="auto">' + escHtml(qt.artist) + '</div></div>' +
            '<div class="swst-row-badge">' + (qt.durationSec > 0 ? fmtTime(qt.durationSec) : '') + '</div></div>';
        });
      }
      html += '</div></div>';
    } else {
      html +=
        '<div class="swst-apps-subbar">' +
          '<div class="swst-section-label">🎵 ' + (ar ? 'تطبيقات الميديا (' + allApps.length + ')' : (ru ? 'Медиа приложения (' + allApps.length + ')' : 'Media Apps (' + allApps.length + ')')) + '</div>' +
          '<button type="button" class="swst-mini-btn swst-apps-refresh-btn" id="swst-apps-refresh" title="' + (ar ? 'تحديث قائمة التطبيقات' : (ru ? 'Обновить список' : 'Refresh Apps')) + '">↻ ' + (ar ? 'تحديث' : (ru ? 'Обн.' : 'Refresh')) + '</button>' +
          '<button type="button" class="swst-search-icon-btn' + (showAppsSearch ? ' active' : '') + '" id="swst-apps-search-toggle" title="' + tri('بحث', 'Search', 'Поиск') + '"><svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><circle cx="11" cy="11" r="7"/><line x1="20" y1="20" x2="16.2" y2="16.2"/></svg></button>' +
        '</div>' +
        (showAppsSearch
          ? ('<div class="swst-toolbar"><input type="text" class="swst-search-input" id="swst-apps-search" placeholder="' + (ar ? 'ابحث عن تطبيق ميديا...' : (ru ? 'Поиск приложения...' : 'Search media apps...')) + '" value="' + escHtml(appsQuery) + '"></div>')
          : '') +
        '<div class="swst-apps-lists-scroll">';

      if (!visibleApps.length) {
        html += '<div class="swst-empty">' + (ar ? 'لم يتم العثور على تطبيقات وسائط' : (ru ? 'Приложения не найдены' : 'No installed media apps found')) + '</div>';
      } else {
        html += '<div class="swst-apps-grid-2col">';
        visibleApps.forEach(function (app) {
          var realIdx = allApps.indexOf(app);
          html +=
            '<div class="swst-app-tile' + (app.selected ? ' selected' : '') + '" data-appidx="' + realIdx + '">' +
              (app.icon
                ? ('<img class="swst-app-tile-icon" src="' + app.icon + '" alt="">')
                : ('<div class="swst-app-tile-icon fallback">' + fallbackMusicSvg + '</div>')) +
              '<div class="swst-app-tile-meta">' +
                '<div class="swst-app-tile-name" dir="auto">' + escHtml(app.label) + '</div>' +
                '<div class="swst-app-tile-pkg" dir="ltr">' + escHtml(app.pkg || '') + '</div>' +
              '</div>' +
              '<button type="button" class="swst-app-tile-open" data-appopen="' + realIdx + '" title="' + (ar ? 'فتح التطبيق' : (ru ? 'Открыть' : 'Open App')) + '">↗</button>' +
              (app.selected ? '<span class="swst-app-tile-check" aria-hidden="true">✓</span>' : '') +
            '</div>';
        });
        html += '</div>';
      }
      html += '</div></div>';
    }
    body.innerHTML = html;

    function simSelectApp(a) {
      simDb.apps.forEach(function (item) { item.selected = (item.pkg === a.pkg); });
      window.simSwitchShineWaveSource('EXTERNAL_APP');
      renderBody();
    }

    var aPrev = document.getElementById('swst-apps-prev');
    var aPlay = document.getElementById('swst-apps-play');
    var aNext = document.getElementById('swst-apps-next');
    var aShuf = document.getElementById('swst-apps-shuffle');
    var aRep = document.getElementById('swst-apps-repeat');
    var aQ = document.getElementById('swst-apps-queue');
    var aQBack = document.getElementById('swst-apps-queue-back');
    var aSeekTrack = document.getElementById('swst-apps-seek-track');
    var aHubOpen = document.getElementById('swst-apps-hub-core');
    var aRefresh = document.getElementById('swst-apps-refresh');
    var aSearchTog = document.getElementById('swst-apps-search-toggle');
    var aSearchInp = document.getElementById('swst-apps-search');

    if (typeof bindTrackBtnLongPress === 'function') {
      bindTrackBtnLongPress(aPrev, false);
      bindTrackBtnLongPress(aNext, true);
    }
    if (aPlay) aPlay.addEventListener('click', triggerStudioPlayPause);
    if (aShuf) aShuf.addEventListener('click', function () {
      var m = window.ShineWaveCardState || {};
      var b = bridge();
      if (b) b.toggleShineWaveShuffle();
      else {
        m.shuffle = !m.shuffle;
        if (window.refreshShineWaveCardUI) window.refreshShineWaveCardUI();
        renderPlayerHeader();
      }
    });
    if (aRep) aRep.addEventListener('click', function () {
      var m = window.ShineWaveCardState || {};
      var b = bridge();
      if (b) b.cycleShineWaveRepeat();
      else {
        m.repeatMode = (m.repeatMode === 'OFF') ? 'ALL' : (m.repeatMode === 'ALL' ? 'ONE' : 'OFF');
        if (window.refreshShineWaveCardUI) window.refreshShineWaveCardUI();
        renderPlayerHeader();
      }
    });
    function toggleAppsQueue() {
      appsViewMode = (appsViewMode === 'queue') ? 'apps' : 'queue';
      if (appsViewMode === 'queue') {
        if (bridge() && bridge().requestShineWaveQueue) bridge().requestShineWaveQueue();
        else queueData = { items: simDb.localTracks.map(function (t, i) { return { index: i, id: t.id, title: t.title, artist: t.artist, durationSec: t.durationSec, active: i === simDb.localIdx }; }) };
      }
      renderPlayerHeader();
      renderBody();
    }
    function openActiveSourceApp() {
      if (!activeApp) return;
      if (bridge()) {
        bridge().selectShineWaveExternalApp(activeApp.pkg, activeApp.label, true);
        window.closeShineWaveStudio();
      } else {
        simSelectApp(activeApp);
        if (window.showShineWaveStudioToast) window.showShineWaveStudioToast((ar ? 'تم فتح ' : (ru ? 'Открытие ' : 'Opening ')) + activeApp.label);
      }
    }
    if (aHubOpen) aHubOpen.addEventListener('click', openActiveSourceApp);
    if (aQ) aQ.addEventListener('click', toggleAppsQueue);
    if (aQBack) aQBack.addEventListener('click', toggleAppsQueue);

    if (aSeekTrack) {
      var appsScrubbing = false;
      function calcAppsRatio(ev) {
        var pt = (ev.touches && ev.touches[0]) ? ev.touches[0] : ev;
        var rect = aSeekTrack.getBoundingClientRect();
        return Math.max(0, Math.min(1, (pt.clientX - rect.left) / Math.max(1, rect.width)));
      }
      function moveAppsScrub(ev) {
        if (!appsScrubbing) return;
        var m = window.ShineWaveCardState || {};
        var effDur = m.dur > 0 ? m.dur : 225;
        m.pos = Math.round(calcAppsRatio(ev) * effDur);
        window.syncShineWaveStudioTime(m.pos, effDur);
        if (window.refreshShineWaveCardUI) window.refreshShineWaveCardUI();
        if (ev.cancelable) ev.preventDefault();
      }
      function endAppsScrub() {
        if (!appsScrubbing) return;
        appsScrubbing = false;
        isUserScrubbing = false;
        var m = window.ShineWaveCardState || {};
        if (bridge()) bridge().seekMediaTo(Math.round(m.pos || 0));
      }
      aSeekTrack.addEventListener('touchstart', function (ev) {
        appsScrubbing = true;
        isUserScrubbing = true;
        moveAppsScrub(ev);
      }, { passive: false });
      aSeekTrack.addEventListener('touchmove', moveAppsScrub, { passive: false });
      aSeekTrack.addEventListener('touchend', endAppsScrub);
      aSeekTrack.addEventListener('mousedown', function (ev) {
        appsScrubbing = true;
        isUserScrubbing = true;
        moveAppsScrub(ev);
      });
      window.addEventListener('mousemove', moveAppsScrub);
      window.addEventListener('mouseup', endAppsScrub);
      appsSeekCleanup = function () {
        window.removeEventListener('mousemove', moveAppsScrub);
        window.removeEventListener('mouseup', endAppsScrub);
      };
    }

    if (isQueueActive) {
      body.querySelectorAll('[data-qidx]').forEach(function (rEl) {
        rEl.addEventListener('click', function () {
          var idx = parseInt(rEl.getAttribute('data-qidx'), 10);
          if (bridge()) bridge().playShineWaveQueueIndex(idx);
          else {
            simDb.localIdx = idx;
            queueData = { items: simDb.localTracks.map(function (t, i) { return { index: i, id: t.id, title: t.title, artist: t.artist, durationSec: t.durationSec, active: i === idx }; }) };
            window.ShineWaveCardState.title = simDb.localTracks[idx].title;
            window.ShineWaveCardState.artist = simDb.localTracks[idx].artist;
            window.ShineWaveCardState.playing = true;
            window.refreshShineWaveCardUI();
          }
          renderPlayerHeader();
          renderBody();
        });
      });
      return;
    }

    if (aRefresh) aRefresh.addEventListener('click', function () {
      if (bridge() && bridge().getShineWaveExternalApps) bridge().getShineWaveExternalApps();
      else {
        appsData = { apps: simDb.apps };
        renderBody();
      }
    });
    if (aSearchTog) aSearchTog.addEventListener('click', function () {
      appsSearchOpen = !appsSearchOpen;
      if (!appsSearchOpen && appsQuery) appsQuery = '';
      renderBody();
      if (appsSearchOpen) {
        var box = document.getElementById('swst-apps-search');
        if (box) box.focus();
      }
    });
    if (aSearchInp) {
      aSearchInp.addEventListener('input', function () {
        appsQuery = aSearchInp.value || '';
        renderBody();
        var refocused = document.getElementById('swst-apps-search');
        if (refocused) {
          refocused.focus();
          try { refocused.setSelectionRange(refocused.value.length, refocused.value.length); } catch (e) {}
        }
      });
    }

    body.querySelectorAll('[data-appopen]').forEach(function (b) {
      b.addEventListener('click', function (e) {
        e.stopPropagation();
        var a = allApps[parseInt(b.getAttribute('data-appopen'), 10)];
        if (!a) return;
        if (bridge()) {
          bridge().selectShineWaveExternalApp(a.pkg, a.label, true);
          window.closeShineWaveStudio();
        } else {
          simSelectApp(a);
          window.closeShineWaveStudio();
        }
      });
    });
    body.querySelectorAll('[data-appidx]').forEach(function (cardEl) {
      cardEl.addEventListener('click', function () {
        var a = allApps[parseInt(cardEl.getAttribute('data-appidx'), 10)];
        if (!a) return;
        if (bridge()) bridge().selectShineWaveExternalApp(a.pkg, a.label, false);
        else simSelectApp(a);
      });
    });
  }

  // Auto-open studio in browser simulation if #studio or ?studio is present
  try {
    if (window.location && (window.location.hash.indexOf('studio') !== -1 || window.location.search.indexOf('studio') !== -1)) {
      window.addEventListener('DOMContentLoaded', function () {
        setTimeout(function () {
          if (typeof window.openShineWaveStudio === 'function') {
            window.openShineWaveStudio('LOCAL_MUSIC');
          }
        }, 400);
      });
    }
  } catch (e) {}
})();
