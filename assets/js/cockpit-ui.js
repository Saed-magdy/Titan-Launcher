/**
 * ============================================================================
 * COCKPIT UI — Instant 0ms HUD, Controls, Modals, Apps & CAN Telemetry (Phase 1)
 * ============================================================================
 * Executes immediately on first load without waiting for the 3D WebGL engine.
 */
    /* ========================================================
       INSTANT 0MS BUTTON TAP HANDLER (Zero delay)
       ======================================================== */
    function setupInstantButtons() {
      const buttonActions = [
        { id: 'btn-header-settings', fn: openSettings },
        { id: 'btn-lgt-hazard', fn: () => toggleFlasher('hazard') },
        { id: 'btn-lgt-fog', fn: () => toggleLight('fog') },
        { id: 'btn-lgt-dipped', fn: () => toggleLight('dipped') },
        { id: 'btn-lgt-pos', fn: () => toggleLight('position') },
        { id: 'btn-lgt-main', fn: () => toggleLight('main') },
                        { id: 'btn-win-toggle', fn: toggleAllWindows },
        { id: 'btn-side-trunk', fn: toggleTrunk },
        { id: 'btn-side-sunroof', fn: openSunroofModal },
        { id: 'tpms-badge', fn: openTpmsModal }
      ];

      buttonActions.forEach(item => {
        const el = document.getElementById(item.id);
        if (!el) return;
        let lastTouchTime = 0;
        let lastTriggerTime = 0;
        let sx = 0, sy = 0;
        let moved = false;
        let cancelled = false;

        const fire = () => {
          const now = Date.now();
          if (now - lastTriggerTime < 220) return;
          lastTriggerTime = now;
          item.fn();
        };

        el.addEventListener('touchstart', (e) => {
          moved = false;
          cancelled = false;
          lastTouchTime = Date.now();
          if (e.touches && e.touches[0]) {
            sx = e.touches[0].clientX;
            sy = e.touches[0].clientY;
          }
          el.classList.add('instant-active');
        }, { passive: true });

        el.addEventListener('touchmove', (e) => {
          if (moved || !e.touches || !e.touches[0]) return;
          if (Math.abs(e.touches[0].clientX - sx) > 10 || Math.abs(e.touches[0].clientY - sy) > 10) {
            moved = true;
            el.classList.remove('instant-active');
          }
        }, { passive: true });

        const cancelTouch = () => {
          cancelled = true;
          el.classList.remove('instant-active');
        };
        el.addEventListener('touchcancel', cancelTouch, { passive: true });
        el.addEventListener('pointercancel', cancelTouch, { passive: true });

        el.addEventListener('touchend', (e) => {
          lastTouchTime = Date.now();
          el.classList.remove('instant-active');
          if (!moved && !cancelled) {
            if (e.cancelable) e.preventDefault();
            e.stopPropagation();
            fire();
          }
        }, { passive: false });

        el.onclick = (e) => {
          if (Date.now() - lastTouchTime < 600) {
            if (e && e.cancelable) e.preventDefault();
            if (e) e.stopPropagation();
            return;
          }
          if (e && e.cancelable) e.preventDefault();
          if (e) e.stopPropagation();
          fire();
        };
      });
    }

    /* ========================================================
       DIGITAL CLOCK & DATE (Top-Left HUD Column)
       ======================================================== */
    window.__nativeClockSync = null;

    function updateOfflineTimeUi(guardEnabled, tzMode) {
      const chk = document.getElementById('chk-offline-time-guard');
      if (chk) chk.checked = !!guardEnabled;
      const pillsRow = document.getElementById('offline-tz-pills-row');
      if (pillsRow) pillsRow.classList.toggle('disabled', !guardEnabled);
      const norm = (tzMode === 'utc2' || tzMode === 'utc3' || tzMode === 'utc4') ? tzMode : 'auto';
      ['auto', 'utc2', 'utc3', 'utc4'].forEach(function (m) {
        const b = document.getElementById('tz-mode-' + m);
        if (b) b.classList.toggle('active', m === norm);
      });
    }

    // Still on China time in Auto mode: ask the driver to pick the local time zone
    // (shown in the settings card, and once as a short message after start).
    var offlineTzHintShown = false;
    function showOfflineTzChoiceHint(needsChoice) {
      const desc = document.getElementById('desc-offline-time');
      const dict = (typeof I18N !== 'undefined' && I18N[state.lang]) || (typeof I18N !== 'undefined' ? I18N['en'] : {});
      if (desc) {
        desc.innerText = needsChoice ? (dict['offline_tz_choose'] || 'Head unit is on China time: choose your time zone below')
                                     : (dict['desc-offline-time'] || 'Prevent reverting to China time when offline');
        desc.style.color = needsChoice ? '#fbbf24' : '';
      }
      if (needsChoice && !offlineTzHintShown && typeof showLauncherToast === 'function') {
        offlineTzHintShown = true;
        showLauncherToast(dict['offline_tz_choose_toast'] || 'Clock: choose your time zone in Settings', 6000);
      }
    }

    window.onNativeClockSync = function (syncObj) {
      try {
        const parsed = typeof syncObj === 'string' ? JSON.parse(syncObj) : syncObj;
        if (!parsed || typeof parsed !== 'object') return;
        window.__nativeClockSync = {
          guardEnabled: !!parsed.guardEnabled,
          tzMode: parsed.tzMode || 'auto',
          tzId: parsed.tzId || '',
          tzOffsetMs: typeof parsed.tzOffsetMs === 'number' ? parsed.tzOffsetMs : null,
          utcMs: typeof parsed.utcMs === 'number' ? parsed.utcMs : Date.now(),
          receivedPerfMs: performance.now()
        };
        if (typeof state !== 'undefined') {
          state.offlineTimeGuard = !!parsed.guardEnabled;
          state.offlineTzMode = parsed.tzMode || 'auto';
        }
        updateOfflineTimeUi(!!parsed.guardEnabled, parsed.tzMode || 'auto');
        showOfflineTzChoiceHint(!!parsed.needsChoice);
        if (typeof window.updateClock === 'function') window.updateClock();
      } catch (e) {}
    };

    window.pollNativeClockSync = function () {
      if (window.AndroidBridge && typeof window.AndroidBridge.getClockSyncJson === 'function') {
        try {
          const raw = window.AndroidBridge.getClockSyncJson();
          if (raw) window.onNativeClockSync(raw);
        } catch (e) {}
      }
    };

    function startDigitalClock() {
      function updateClock() {
        const sync = window.__nativeClockSync;
        const useNativeOffset = !!(sync && sync.guardEnabled && typeof sync.tzOffsetMs === 'number' && typeof sync.utcMs === 'number');
        let hours, minutes, dayIdx, dateNum, monthIdx, yearNum;
        if (useNativeOffset) {
          const liveUtcMs = sync.utcMs + (performance.now() - sync.receivedPerfMs);
          const shifted = new Date(liveUtcMs + sync.tzOffsetMs);
          hours = shifted.getUTCHours();
          minutes = String(shifted.getUTCMinutes()).padStart(2, '0');
          dayIdx = shifted.getUTCDay();
          dateNum = shifted.getUTCDate();
          monthIdx = shifted.getUTCMonth();
          yearNum = shifted.getUTCFullYear();
        } else {
          const now = new Date();
          hours = now.getHours();
          minutes = String(now.getMinutes()).padStart(2, '0');
          dayIdx = now.getDay();
          dateNum = now.getDate();
          monthIdx = now.getMonth();
          yearNum = now.getFullYear();
        }
        const isPM = hours >= 12;
        hours = hours % 12;
        hours = hours ? hours : 12;
        const timeDigits = String(hours).padStart(2, '0') + ':' + minutes;

        const monthsEn = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'];
        const monthsFullEn = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
        const monthsShortEn = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
        const monthsAr = [
          '\u064A\u0646\u0627\u064A\u0631', '\u0641\u0628\u0631\u0627\u064A\u0631', '\u0645\u0627\u0631\u0633', '\u0623\u0628\u0631\u064A\u0644',
          '\u0645\u0627\u064A\u0648', '\u064A\u0648\u0646\u064A\u0648', '\u064A\u0648\u0644\u064A\u0648', '\u0623\u063A\u0633\u0637\u0633',
          '\u0633\u0628\u062A\u0645\u0628\u0631', '\u0623\u0643\u062A\u0648\u0628\u0631', '\u0646\u0648\u0641\u0645\u0628\u0631', '\u062F\u064A\u0633\u0645\u0628\u0631'
        ];
        const daysEn = ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'];
        const daysFullEn = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
        const daysShortEn = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
        const daysAr = [
          '\u0627\u0644\u0623\u062D\u062F', '\u0627\u0644\u0625\u062B\u0646\u064A\u0646', '\u0627\u0644\u062B\u0644\u0627\u062B\u0627\u0621', '\u0627\u0644\u0623\u0631\u0628\u0639\u0627\u0621',
          '\u0627\u0644\u062E\u0645\u064A\u0633', '\u0627\u0644\u062C\u0645\u0639\u0629', '\u0627\u0644\u0633\u0628\u062A'
        ];
        const isArabic = (state.lang === 'ar');
        const fmtDigits = (v) => (typeof window.toLangDigits === 'function' ? window.toLangDigits(v) : String(v));
        const dayStr = isArabic ? daysAr[dayIdx] : daysEn[dayIdx];
        const ampmStr = isArabic ? (isPM ? '\u0645' : '\u0635') : (isPM ? 'PM' : 'AM');
        const monthDayStr = isArabic
          ? fmtDigits(dateNum + ' ' + monthsAr[monthIdx])
          : (monthsEn[monthIdx] + ' ' + String(dateNum).padStart(2, '0'));

        const fullDateStr = isArabic
          ? fmtDigits(daysAr[dayIdx] + '\u060C ' + dateNum + ' ' + monthsAr[monthIdx] + ' ' + yearNum)
          : (daysShortEn[dayIdx] + ', ' + dateNum + ' ' + monthsShortEn[monthIdx] + ' ' + yearNum);

        const displayTimeDigits = fmtDigits(timeDigits);

        const elDate = document.getElementById('sb-date-text');
        if (elDate && elDate.textContent !== fullDateStr) elDate.textContent = fullDateStr;

        const elTime = document.getElementById('clock-digits');
        const elAmpm = document.getElementById('clock-ampm');
        if (elTime && elTime.textContent !== displayTimeDigits) elTime.textContent = displayTimeDigits;
        if (elAmpm && elAmpm.textContent !== ampmStr) elAmpm.textContent = ampmStr;
      }
      window.updateClock = updateClock;
      updateClock();
      setInterval(updateClock, 1000);
    }

    function updateLicensePlateText(text) {
      state.plateText = text;
      if (typeof updateLicensePlateCanvas === 'function') updateLicensePlateCanvas(text);
    }

    function setRoofOption(opt) {
      state.roofOption = opt;
      const bBlack = document.getElementById('roof-btn-black');
      const bBody = document.getElementById('roof-btn-body');
      if (opt === 'black') {
        if (bBlack) bBlack.classList.add('active');
        if (bBody) bBody.classList.remove('active');
      } else {
        if (bBody) bBody.classList.add('active');
        if (bBlack) bBlack.classList.remove('active');
      }
      if (typeof updateCarPaint === 'function') updateCarPaint();
    }

    function setLipOption(opt) {
      state.lipOption = opt;
      const bOrange = document.getElementById('lip-btn-orange');
      const bYellow = document.getElementById('lip-btn-yellow');
      if (bOrange) bOrange.classList.toggle('active', opt === 'orange');
      if (bYellow) bYellow.classList.toggle('active', opt === 'yellow');
      if (typeof updateCarPaint === 'function') updateCarPaint();
    }

        function setSeatOption(opt) {
      state.seatOption = opt || 'sport';
      const bSport = document.getElementById('seat-btn-sport');
      const bBlack = document.getElementById('seat-btn-black');
      const bYellow = document.getElementById('seat-btn-yellow');
      if (bSport) bSport.classList.toggle('active', state.seatOption === 'sport');
      if (bBlack) bBlack.classList.toggle('active', state.seatOption === 'black');
      if (bYellow) bYellow.classList.toggle('active', state.seatOption === 'yellow');
      if (typeof updateCarPaint === 'function') updateCarPaint();
    }
    window.setSeatOption = setSeatOption;

    function toggleTrunk() {
      // SAFETY GUARD: match CanBusClient.TRUNK_MAX_SPEED_KMH (0 km/h) so the 3D trunk NEVER animates open while moving!
      const liveSpeed = Number((state.telemetry && state.telemetry.speed) || 0);
      if (liveSpeed > 0) {
        sendCanCommand('VEHICLE_TUNK_CONTROL', 2); // Let Java trigger the bilingual safety toast
        return;
      }
      // Trunk opens; button triggers momentary pulse glow
      manualDoorLockUntil.trunk = Date.now() + 15000;
      state.targetDoors.trunk = 1;
      const btn = document.getElementById('btn-side-trunk');
      if (btn) {
        btn.classList.add('pulse-active');
        setTimeout(() => btn.classList.remove('pulse-active'), 1200);
      }
      if (typeof snapCameraToDoor === 'function') snapCameraToDoor('trunk'); // Smoothly rotate 3D camera to focus on trunk
      idleRenderCountdown = 120;
      requestRender();
      sendCanCommand('VEHICLE_TUNK_CONTROL', 2);
    }

    window.__onTrunkRefused = function () {
      manualDoorLockUntil.trunk = 0;
      state.targetDoors.trunk = (lastCanDoors && lastCanDoors.trunk) ? 1 : 0;
      const btn = document.getElementById('btn-side-trunk');
      if (btn) btn.classList.remove('pulse-active', 'active');
      if (typeof smoothReturnToHeroAngle === 'function') smoothReturnToHeroAngle();
      requestRender();
    };

                
    function resetSunroofInactivityTimer() {
      clearTimeout(sunroofInactivityTimer);
      sunroofInactivityTimer = setTimeout(() => {
        closeSunroofModal();
      }, 10000); // 10 seconds of inactivity auto-dismiss per user specification
    }

    function toggleSunroof() {
      openSunroofModal();
    }

    function openSunroofModal() {
      const modal = document.getElementById('sunroof-modal');
      const btn = document.getElementById('btn-side-sunroof');
      if (btn) {
        btn.classList.add('pulse-active');
        setTimeout(() => btn.classList.remove('pulse-active'), 1200);
      }
      if (modal) {
        const isClosed = (modal.style.display === 'none' || modal.style.display === '');
        if (isClosed) {
          modal.style.display = 'block';
          resetSunroofInactivityTimer();
          ['open', 'close', 'tilt', 'stop'].forEach(k => {
            const b = document.getElementById('btn-sr-' + k);
            if (b) b.classList.toggle('active', k === state.sunroof);
          });
        } else {
          closeSunroofModal();
        }
      }
      idleRenderCountdown = 60;
      requestRender();
    }

    function closeSunroofModal(e) {
      clearTimeout(sunroofInactivityTimer);
      const modal = document.getElementById('sunroof-modal');
      if (modal) modal.style.display = 'none';
      idleRenderCountdown = 60;
      requestRender();
    }

    function selectSunroofAction(cmd) {
      resetSunroofInactivityTimer();
      manualSunroofCooldown = Date.now() + 5000;
      controlSunroof(cmd);
      const b = document.getElementById('btn-sr-' + cmd);
      if (b) {
        b.classList.add('pulse-active');
        setTimeout(() => b.classList.remove('pulse-active'), 1200);
      }
    }

    function applySunroofVisualState(cmd, persist) {
      if (!cmd) return;
      const norm = String(cmd).toLowerCase();
      state.sunroof = norm;
      if (persist !== false) {
        try { localStorage.setItem('shine_sunroof_user_state', norm); } catch (e) {}
      }
      ['open', 'close', 'tilt', 'stop'].forEach(k => {
        const b = document.getElementById('btn-sr-' + k);
        if (b) b.classList.toggle('active', k === norm);
      });

      if (norm === 'close') {
        targetSunroofRotX = 0;
        targetSunroofPosZ = SUNROOF_PIVOT_Z;
        targetSunroofPosY = SUNROOF_PIVOT_Y;
      } else if (norm === 'open') {
        targetSunroofRotX = -0.015;
        targetSunroofPosZ = SUNROOF_PIVOT_Z - 480;
        targetSunroofPosY = SUNROOF_PIVOT_Y - 35;
      } else if (norm === 'tilt') {
        targetSunroofRotX = 12 * Math.PI / 180; // 12 degrees upward angle pivoting on front edge
        targetSunroofPosZ = SUNROOF_PIVOT_Z;
        targetSunroofPosY = SUNROOF_PIVOT_Y;
      }

      idleRenderCountdown = 90;
      requestRender();
    }

    function controlSunroof(cmd) {
      applySunroofVisualState(cmd, true);

      if (cmd === 'close') {
        sendCanCommand('SUNROOF_CONTROL', 3); // 3 = Close on Dongfeng C65
      } else if (cmd === 'open') {
        sendCanCommand('SUNROOF_CONTROL', 2); // 2 = Open on Dongfeng C65
      } else if (cmd === 'tilt') {
        sendCanCommand('SUNROOF_CONTROL', 1); // 1 = Tilt on Dongfeng C65
      } else if (cmd === 'stop') {
        if (sunroofPivot) {
          targetSunroofRotX = sunroofPivot.rotation.x;
          targetSunroofPosZ = sunroofPivot.position.z;
          targetSunroofPosY = sunroofPivot.position.y;
        }
        sendCanCommand('SUNROOF_CONTROL', 4); // 4 = Stop on Dongfeng C65
      }
    }

    // Instant tap opens sunroof menu directly

    function toggleWindow(doorKey) {
      if (!doorKey || windowStates[doorKey] === undefined) return;

      const curPos = windowOffsets[doorKey];
      const targetPos = targetWindowOffsets[doorKey];
      const isMoving = Math.abs(targetPos - curPos) > 6;

      const canCmd = (doorKey === 'fl') ? 'DRIVER_WINDOW_CONTROL' :
                     (doorKey === 'fr') ? 'PAS_WIDOW_CONTROL' :
                     (doorKey === 'rl') ? 'LEFT_BACK_WINDOW_CONTROL' : 'RIGHT_BACK_WINDOW_CONTROL';

      if (isMoving) {
        // Window is currently in motion -> TAP STOPS IT MIDWAY!
        targetWindowOffsets[doorKey] = curPos;
        sendCanCommand(canCmd, 3);
        windowStates[doorKey] = (curPos < -165);
      } else {
        // Window is stationary
        if (curPos < -20 && curPos > -310) {
          // Stopped midway -> TAP RESUMES IN SAME DIRECTION!
          if (windowLastDirection[doorKey] === 'down') {
            targetWindowOffsets[doorKey] = -330;
            windowStates[doorKey] = true;
            sendCanCommand(canCmd, 2);
          } else {
            targetWindowOffsets[doorKey] = 0;
            windowStates[doorKey] = false;
            sendCanCommand(canCmd, 1);
          }
        } else if (curPos >= -20) {
          // Fully closed / at top -> Roll down (Open)
          targetWindowOffsets[doorKey] = -330;
          windowLastDirection[doorKey] = 'down';
          windowStates[doorKey] = true;
          sendCanCommand(canCmd, 2);
        } else {
          // Fully open / at bottom -> Roll up (Close)
          targetWindowOffsets[doorKey] = 0;
          windowLastDirection[doorKey] = 'up';
          windowStates[doorKey] = false;
          sendCanCommand(canCmd, 1);
        }
      }

      updateAllWindowsButtonState();
      idleRenderCountdown = 120;
      requestRender();
    }

    function toggleAllWindows() {
      const btn = document.getElementById('btn-win-toggle');
      if (btn) {
        btn.classList.add('pulse-active');
        setTimeout(() => btn.classList.remove('pulse-active'), 1200);
      }
      const anyMoving = ['fl', 'fr', 'rl', 'rr'].some(k => Math.abs(targetWindowOffsets[k] - windowOffsets[k]) > 6);
      if (anyMoving) {
        // Stop all moving windows
        ['fl', 'fr', 'rl', 'rr'].forEach(k => {
          targetWindowOffsets[k] = windowOffsets[k];
          windowStates[k] = (windowOffsets[k] < -165);
        });
        sendCanCommand('ALL_WINDOW_CONTROL', 3);
      } else {
        const anyOpen = ['fl', 'fr', 'rl', 'rr'].some(k => windowOffsets[k] < -20);
        const newState = !anyOpen;
        if (newState && windowsHoldRequired()) {
          // Car is moving: opening all four windows needs a press-and-hold.
          const heldMs = winPressStartedAt ? (Date.now() - winPressStartedAt) : 0;
          winPressStartedAt = 0;
          if (heldMs < WIN_HOLD_MS) {
            const msg = state.lang === 'ar'
              ? 'السيارة تتحرك: اضغط مطولاً لفتح كل النوافذ'
              : (state.lang === 'ru'
                ? 'Машина едет: удерживайте кнопку, чтобы открыть все окна'
                : 'Car is moving: press and hold to open all windows');
            showLauncherToast(msg, 2400);
            return;
          }
        }
        ['fl', 'fr', 'rl', 'rr'].forEach((key) => {
          targetWindowOffsets[key] = newState ? -330 : 0;
          windowLastDirection[key] = newState ? 'down' : 'up';
          windowStates[key] = newState;
        });
        sendCanCommand('ALL_WINDOW_CONTROL', newState ? 2 : 1);
      }
      idleRenderCountdown = 120;
      requestRender();
    }

    // While the car is moving (above walking speed), opening all four
    // windows needs a press-and-hold of WIN_HOLD_MS, so a brushed or
    // accidental tap cannot open them at speed. Closing and stopping stay
    // one tap. The press start is recorded here; toggleAllWindows() runs
    // when the finger is lifted and checks how long it was held.
    const WIN_HOLD_MS = 600;
    const WIN_HOLD_MIN_SPEED_KMH = 5;
    let winPressStartedAt = 0;
    function windowsHoldRequired() {
      return Number((state.telemetry && state.telemetry.speed) || 0) > WIN_HOLD_MIN_SPEED_KMH;
    }
    (function initWindowsHold() {
      const btn = document.getElementById('btn-win-toggle');
      if (!btn) return;
      const start = () => {
        winPressStartedAt = Date.now();
        const anyOpen = ['fl', 'fr', 'rl', 'rr'].some(k => windowOffsets[k] < -20);
        if (windowsHoldRequired() && !anyOpen) btn.classList.add('hold-arming');
      };
      const end = () => btn.classList.remove('hold-arming');
      btn.addEventListener('touchstart', start, { passive: true });
      btn.addEventListener('pointerdown', start, { passive: true });
      ['touchend', 'touchcancel', 'pointerup', 'pointercancel', 'pointerleave'].forEach(ev =>
        btn.addEventListener(ev, end, { passive: true }));
    })();

    function updateAllWindowsButtonState() {
      // Buttons do not retain permanent active glow per user specification
    }

    function controlWindows(cmd) {
      if (cmd === 'all_down') {
        ['fl', 'fr', 'rl', 'rr'].forEach(k => {
          targetWindowOffsets[k] = -330;
          windowLastDirection[k] = 'down';
          windowStates[k] = true;
        });
        sendCanCommand('ALL_WINDOW_CONTROL', 2);
      } else if (cmd === 'all_up') {
        ['fl', 'fr', 'rl', 'rr'].forEach(k => {
          targetWindowOffsets[k] = 0;
          windowLastDirection[k] = 'up';
          windowStates[k] = false;
        });
        sendCanCommand('ALL_WINDOW_CONTROL', 1);
      } else if (cmd === 'all_stop') {
        ['fl', 'fr', 'rl', 'rr'].forEach(k => {
          targetWindowOffsets[k] = windowOffsets[k];
          windowStates[k] = (windowOffsets[k] < -165);
        });
        sendCanCommand('ALL_WINDOW_CONTROL', 3);
      }
      updateAllWindowsButtonState();
      idleRenderCountdown = 120;
      requestRender();
    }

    
    function toggleLight(type) {
      manualLightCooldown = Date.now() + 3000;
      if (type === 'fog') {
        state.lights.fog = !state.lights.fog;
        sendCanCommand('FOG_LIGHT', state.lights.fog ? 2 : 1);
      } else if (type === 'dipped') {
        state.lights.dipped = !state.lights.dipped;
        if (state.lights.dipped) state.lights.main = false;
        sendCanCommand('LOW_BEAM', state.lights.dipped ? 2 : 1);
      } else if (type === 'position') {
        state.lights.position = !state.lights.position;
        sendCanCommand('PositionLamp', state.lights.position ? 2 : 1);
      } else if (type === 'main') {
        state.lights.main = !state.lights.main;
        if (state.lights.main) state.lights.dipped = false;
        sendCanCommand('HIGH_BEAM', state.lights.main ? 2 : 1);
      }
      updateLightBarVisuals();
      if (typeof updateLights === 'function') updateLights();
      idleRenderCountdown = 120;
      requestRender();
    }

    function toggleFlasher(side) {
      manualLightCooldown = Date.now() + 3000;
      if (side === 'left') {
        state.flashers.left = !state.flashers.left;
        if (state.flashers.left) {
          state.flashers.right = false;
          state.flashers.hazard = false;
        }
        sendCanCommand('LEFT_DIRECTION_LIGHT', state.flashers.left ? 2 : 1);
      } else if (side === 'right') {
        state.flashers.right = !state.flashers.right;
        if (state.flashers.right) {
          state.flashers.left = false;
          state.flashers.hazard = false;
        }
        sendCanCommand('RIGHT_DIRECTION_LIGHT', state.flashers.right ? 2 : 1);
      } else if (side === 'hazard') {
        state.flashers.hazard = !state.flashers.hazard;
        if (state.flashers.hazard) {
          state.flashers.left = false;
          state.flashers.right = false;
        }
        sendCanCommand('WARNING_LIGHT', state.flashers.hazard ? 2 : 1);
      }
      flasherPhase = true;
      flasherTimer = 0;
      updateLightBarVisuals();
      if (typeof updateLights === 'function') updateLights();
      idleRenderCountdown = 120;
      requestRender();
    }

    function updateLightBarVisuals() {
      const isLeftFlashing = (state.flashers.left || state.flashers.hazard) && flasherPhase;
      const isRightFlashing = (state.flashers.right || state.flashers.hazard) && flasherPhase;
      const isHazardFlashing = state.flashers.hazard && flasherPhase;

      const btnHazard = document.getElementById('btn-lgt-hazard');
      const btnFog = document.getElementById('btn-lgt-fog');
      const btnDipped = document.getElementById('btn-lgt-dipped');
      const btnPos = document.getElementById('btn-lgt-pos');
      const btnMain = document.getElementById('btn-lgt-main');
      if (btnHazard) btnHazard.classList.toggle('active', isHazardFlashing);
      if (btnFog) btnFog.classList.toggle('active', state.lights.fog);
      if (btnDipped) btnDipped.classList.toggle('active', state.lights.dipped);
      if (btnPos) btnPos.classList.toggle('active', state.lights.position);
      if (btnMain) btnMain.classList.toggle('active', state.lights.main);
    }

    let tpmsCloseTimer = null;

    function openTpmsModal() {
      const modal = document.getElementById('tpms-modal');
      if (!modal) return;
      const box = modal.querySelector('.modal-box');
      if (tpmsCloseTimer) {
        clearTimeout(tpmsCloseTimer);
        tpmsCloseTimer = null;
      }
      if (typeof window.setCar3DFrozen === 'function') {
        window.setCar3DFrozen(true);
      }
      modal.style.display = 'flex';
      if (box) {
        box.classList.remove('twist-out');
        box.classList.remove('twist-in');
        void box.offsetWidth;
        box.classList.add('twist-in');
      }
    }

    function closeTpmsModal(e) {
      if (!e || e.target.id === 'tpms-modal') {
        const modal = document.getElementById('tpms-modal');
        if (!modal || modal.style.display === 'none') return;
        const box = modal.querySelector('.modal-box');
        if (box) {
          box.classList.remove('twist-in');
          box.classList.add('twist-out');
          if (tpmsCloseTimer) clearTimeout(tpmsCloseTimer);
          tpmsCloseTimer = setTimeout(function() {
            modal.style.display = 'none';
            box.classList.remove('twist-out');
            tpmsCloseTimer = null;
            if (typeof window.setCar3DFrozen === 'function') {
              window.setCar3DFrozen(false);
            }
          }, 230);
        } else {
          modal.style.display = 'none';
          if (typeof window.setCar3DFrozen === 'function') {
            window.setCar3DFrozen(false);
          }
        }
      }
    }

    /* ========================================================
       TRIP COMPUTER
       Tap the consumption / range card. Two trips (A and B), counted by Java
       (TripComputer) from the car's odometer and fuel level, also while other
       apps are on screen. Cost = fuel used x the price the driver types once.
       ======================================================== */
    var tripRefreshTimer = null;
    var tripResetArmed = { a: 0, b: 0 };

    function getFuelPrice() {
      try { const v = parseFloat(localStorage.getItem('shine_fuel_price') || ''); return isFinite(v) && v > 0 ? v : 0; } catch (e) { return 0; }
    }

    function saveFuelPrice(v) {
      const n = parseFloat(v);
      try {
        if (isFinite(n) && n > 0 && n < 100000) localStorage.setItem('shine_fuel_price', String(n));
        else localStorage.removeItem('shine_fuel_price');
      } catch (e) {}
      refreshTripModal();
    }
    window.saveFuelPrice = saveFuelPrice;

    function readTripData() {
      if (window.AndroidBridge && window.AndroidBridge.getTripData) {
        try { return JSON.parse(window.AndroidBridge.getTripData() || '{}'); } catch (e) { return {}; }
      }
      // Desktop browser preview: example numbers.
      return {
        a: { km: 42, minutes: 51, fuelL: 3.1, avg: 7.4, avgSpeed: 49, maxSpeed: 108 },
        b: { km: 3, minutes: 9, fuelL: 0.5, avg: null, avgSpeed: 20, maxSpeed: 54 },
        live: false
      };
    }

    function tripTime(minutes, d) {
      const m = Math.max(0, Math.round(minutes || 0));
      const h = Math.floor(m / 60);
      const rest = m % 60;
      const L = window.toLangDigits;
      return (h > 0 ? L(h) + ' ' + d['trip_h'] + ' ' : '') + L(rest) + ' ' + d['trip_min'];
    }

    function renderTripColumn(key, t, d) {
      const col = document.getElementById('trip-col-' + key);
      if (!col) return;
      t = t || {};
      const L = window.toLangDigits;
      const price = getFuelPrice();
      const fuel = typeof t.fuelL === 'number' ? t.fuelL : 0;
      const spdUnit = d['speed_unit'] || 'km/h';
      const rows = [
        [d['trip_km'], L(t.km || 0) + ' ' + d['trip_kmu']],
        [d['trip_time'], tripTime(t.minutes, d)],
        [d['trip_fuel'], L(fuel.toFixed(1)) + ' ' + d['trip_l']],
        [d['trip_avg'], (typeof t.avg === 'number') ? L(t.avg.toFixed(1)) + ' L/100' : d['trip_after5']],
        [d['trip_avg_speed'] || 'Avg speed', L(Math.round(t.avgSpeed || 0)) + ' ' + spdUnit],
        [d['trip_max_speed'] || 'Max speed', L(Math.round(t.maxSpeed || 0)) + ' ' + spdUnit],
        [d['trip_cost'], price > 0 ? L((fuel * price).toFixed(2)) : d['trip_noprice']]
      ];
      col.textContent = '';
      const title = document.createElement('div');
      title.className = 'trip-col-title';
      title.textContent = d['trip_' + key];
      col.appendChild(title);
      rows.forEach(function (r) {
        const row = document.createElement('div');
        row.className = 'trip-row';
        const a = document.createElement('span'); a.textContent = r[0];
        const b = document.createElement('span'); b.textContent = r[1];
        row.appendChild(a); row.appendChild(b);
        col.appendChild(row);
      });
      const btn = document.createElement('button');
      const armed = Date.now() - tripResetArmed[key] < 3000;
      btn.className = 'trip-reset-btn' + (armed ? ' confirm' : '');
      btn.textContent = armed ? d['trip_reset_confirm'] : d['trip_reset'];
      btn.onclick = function () { resetTripPressed(key); };
      col.appendChild(btn);
    }

    function refreshTripModal() {
      const d = I18N[state.lang] || I18N['en'];
      const data = readTripData();
      renderTripColumn('a', data.a, d);
      renderTripColumn('b', data.b, d);
    }

    // Reset needs two taps within 3 seconds, so a trip is not lost by accident.
    function resetTripPressed(key) {
      if (Date.now() - tripResetArmed[key] < 3000) {
        tripResetArmed[key] = 0;
        if (window.AndroidBridge && window.AndroidBridge.resetTrip) {
          try { window.AndroidBridge.resetTrip(key); } catch (e) {}
        }
      } else {
        tripResetArmed[key] = Date.now();
        setTimeout(refreshTripModal, 3100);
      }
      refreshTripModal();
    }

    function openTripModal() {
      const modal = document.getElementById('trip-modal');
      if (!modal) return;
      if (typeof window.setCar3DFrozen === 'function') window.setCar3DFrozen(true);
      const box = document.getElementById('trip-box');
      const ar = state.lang === 'ar';
      if (box) { box.classList.toggle('rtl-mode', ar); box.classList.toggle('ltr-mode', !ar); }
      const input = document.getElementById('trip-fuel-price');
      if (input) { const p = getFuelPrice(); input.value = p > 0 ? String(p) : ''; }
      const chkAutoReset = document.getElementById('chk-trip-a-auto-reset');
      if (chkAutoReset) chkAutoReset.checked = !!state.tripAAutoReset;
      refreshTripModal();
      modal.style.display = 'flex';
      if (tripRefreshTimer) clearInterval(tripRefreshTimer);
      tripRefreshTimer = setInterval(refreshTripModal, 5000);
    }
    window.openTripModal = openTripModal;

    function onTripAAutoResetChanged(checked) {
      state.tripAAutoReset = !!checked;
      try {
        const raw = (window.AndroidBridge && window.AndroidBridge.getSettings) ? window.AndroidBridge.getSettings()
          : localStorage.getItem('shine_cockpit_settings');
        const obj = raw ? JSON.parse(raw) : {};
        obj.tripAAutoReset = state.tripAAutoReset;
        const json = JSON.stringify(obj);
        localStorage.setItem('shine_cockpit_settings', json);
        if (window.AndroidBridge && window.AndroidBridge.saveSettings) {
          window.AndroidBridge.saveSettings(json);
        }
      } catch (e) {}
    }
    window.onTripAAutoResetChanged = onTripAAutoResetChanged;

    function closeTripModal(e) {
      if (e && e.target && e.target.id !== 'trip-modal') return;
      const modal = document.getElementById('trip-modal');
      if (modal) modal.style.display = 'none';
      if (tripRefreshTimer) { clearInterval(tripRefreshTimer); tripRefreshTimer = null; }
      if (typeof window.setCar3DFrozen === 'function') window.setCar3DFrozen(false);
    }
    window.closeTripModal = closeTripModal;

    function openTpmsResetConfirm() {
      const modal = document.getElementById('tpms-confirm-modal');
      if (modal) modal.style.display = 'flex';
    }

    function closeTpmsResetConfirm(e) {
      if (!e || e.target.id === 'tpms-confirm-modal') {
        const modal = document.getElementById('tpms-confirm-modal');
        if (modal) modal.style.display = 'none';
      }
    }

    function confirmTpmsReset() {
      closeTpmsResetConfirm();
      sendCanCommand('TIRE_PRESSURE_RESET', 2);
      state.tpmsWarnings = { fl: false, fr: false, rl: false, rr: false };
      state.tpmsSystemWarn = false;
      state.tpmsResetJustDone = true;
      updateTpmsOverallBadge();

      const dict = I18N[state.lang] || I18N['en'];
      const overlayMsg = document.getElementById('tpms-card-overlay-msg');
      if (overlayMsg) {
        overlayMsg.innerText = '✓ ' + (dict['tpms-card-overlay-msg'] || 'TPMS Reset Completed').replace(/^✓\s*/, '');
        overlayMsg.style.display = 'block';
      }
      const cardStat = document.getElementById('tpms-card-status-text');
      if (cardStat) {
        cardStat.style.color = '#93c5fd';
        cardStat.innerText = '✓ ' + (dict['tpms_reset_completed'] || 'TPMS Reset Completed') +
          ' (' + (dict['tpms_can_bus_sent'] || 'CAN Bus Sent') + ')';
      }
      showLauncherToast(
        '✓ ' + (dict['tpms_reset_command_sent'] || 'TPMS Reset Command Sent to CAN Bus'),
        2400
      );

      setTimeout(() => {
        state.tpmsResetJustDone = false;
        if (overlayMsg) overlayMsg.style.display = 'none';
        updateTpmsOverallBadge();
      }, 6000);
    }

    function updateTpmsTire(tire, info) {
      if (!info) return;
      const isLow = !!info.warn;
      state.tpmsWarnings[tire] = isLow;
      updateTpmsOverallBadge();
    }

    function updateTpmsOverallBadge() {
      const hasWarn = !!(state.tpmsSystemWarn || state.tpmsWarnings.fl || state.tpmsWarnings.fr || state.tpmsWarnings.rl || state.tpmsWarnings.rr);
      const badge = document.getElementById('tpms-badge');
      if (badge) {
        badge.classList.toggle('tpms-warn-state', !!hasWarn);
      }
      const tpmsBox = document.querySelector('#tpms-modal .modal-box');
      if (tpmsBox) tpmsBox.classList.toggle('tpms-warn-state', !!hasWarn);
      const anyCorner = !!(state.tpmsWarnings.fl || state.tpmsWarnings.fr || state.tpmsWarnings.rl || state.tpmsWarnings.rr);
      ['fl', 'fr', 'rl', 'rr'].forEach(function (pos) {
        const icon = document.getElementById('tpms-card-icon-' + pos);
        if (icon) icon.classList.toggle('warn', !!(state.tpmsWarnings[pos] || (state.tpmsSystemWarn && !anyCorner)));
      });
      const cardStat = document.getElementById('tpms-card-status-text');
      const cardDot = document.getElementById('tpms-status-dot');
      if (cardStat && !state.tpmsResetJustDone) {
        const dict = I18N[state.lang] || I18N['en'];
        if (hasWarn) {
          cardStat.style.color = '#fca5a5';
          if (cardDot) { cardDot.style.background = '#fca5a5'; cardDot.style.boxShadow = '0 0 10px rgba(252,165,165,0.9)'; }
          cardStat.innerText = '⚠ ' + (dict['tpms_warning'] || 'WARNING!');
        } else {
          cardStat.style.color = '#86efac';
          if (cardDot) { cardDot.style.background = '#86efac'; cardDot.style.boxShadow = '0 0 10px rgba(134,239,172,0.85)'; }
          cardStat.innerText = dict['tpms_normal'] || 'NORMAL';
        }
      }
    }

    /* ========================================================
       8 & 9. QUICK APP DOCK, APP DRAWER & RAM CLEANER
       ======================================================== */
    function launchDockApp(appKey) {
      const isAr = (typeof state !== 'undefined' && state.lang === 'ar');
      if (appKey === 'vehicle') {
        openSettings();
        switchSettingsTab('vehicle');
        return;
      }
      if (appKey === 'cam360') {
        showLauncherToast(isAr ? '\u062C\u0627\u0631\u064A \u0641\u062A\u062D \u0643\u0627\u0645\u064A\u0631\u0627 \u0663\u0666\u0660\u00B0...' : 'Opening 360\u00B0 Surround Camera...', 1800);
        if (window.AndroidBridge && typeof window.AndroidBridge.openCamera360 === 'function') {
          window.AndroidBridge.openCamera360();
        }
        return;
      }

      if (window.AndroidBridge && typeof window.AndroidBridge.launchApp === 'function') {
        const ok = window.AndroidBridge.launchApp(appKey);
        if (!ok) {
          const dispName = window.localizeAppName ? window.localizeAppName(appKey, appKey, isAr) : appKey;
          const msg = isAr
            ? ('\u0627\u0644\u062A\u0637\u0628\u064A\u0642 \u063A\u064A\u0631 \u0645\u062B\u0628\u062A: ' + dispName)
            : ('App not found on device: ' + appKey.toUpperCase());
          showLauncherToast(msg, 2200);
        }
      } else {
        const dispName = window.localizeAppName ? window.localizeAppName(appKey, appKey, isAr) : appKey;
        showLauncherToast(isAr ? ('\u062C\u0627\u0631\u064A \u062A\u0634\u063A\u064A\u0644: ' + dispName) : ('Launching: ' + appKey.toUpperCase()), 1600);
      }
    }

    /* ========================================================
       CUSTOM QUICK APP SLOTS & SYSTEM INTENTS CONTROLLER
       ======================================================== */


    let _cachedAvailableApps = null;
    window.onInstalledAppsChanged = function() {
      _cachedAvailableApps = null;
      if (typeof renderQuickAppsDeck === 'function') renderQuickAppsDeck();
      const quickModal = document.getElementById('quick-app-select-modal');
      if (quickModal && quickModal.style.display === 'flex') {
        _quickAppsSource = getAllAvailableApps();
        if (typeof renderQuickAppPicker === 'function') renderQuickAppPicker();
      }
      const settingsModal = document.getElementById('settings-modal');
      if (settingsModal && settingsModal.style.display === 'flex' && typeof renderRamExcludeList === 'function') {
        renderRamExcludeList();
      }
      if (document.body.classList.contains('sw-studio-open') && window.AndroidBridge && typeof window.AndroidBridge.getShineWaveExternalApps === 'function') {
        window.AndroidBridge.getShineWaveExternalApps();
      }
    };
    let _quickAppsSource = [];
    function getAllAvailableApps() {
      if (_cachedAvailableApps) return _cachedAvailableApps;
      let apps = [];
      if (window.AndroidBridge && typeof window.AndroidBridge.getInstalledAppsJson === 'function') {
        try {
          const raw = window.AndroidBridge.getInstalledAppsJson();
          if (raw) apps = JSON.parse(raw);
        } catch (e) {
          console.error('Failed to parse installed apps:', e);
        }
      }
      if (Array.isArray(apps)) {
        apps = apps.filter(a => a && a.pkg && a.pkg !== 'org.codeaurora.snapcam' && !a.pkg.toLowerCase().includes('snapcam'));
      }
      if (!apps || apps.length === 0) {
        apps = [
          { name: 'Vehicle Controls', nameAr: '\u0623\u0646\u0638\u0645\u0629 \u0648\u062A\u062D\u0643\u0645 \u0627\u0644\u0633\u064A\u0627\u0631\u0629', pkg: 'vehicle', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><defs><linearGradient id="g_vc" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#5eead4"/><stop offset="100%" stop-color="#6ee7b7"/></linearGradient></defs><rect width="100" height="100" rx="22" fill="url(#g_vc)"/><path d="M28 40h44M28 60h44" stroke="#1e293b" stroke-width="5.5" stroke-linecap="round"/><circle cx="42" cy="40" r="7.5" fill="#fff"/><circle cx="60" cy="60" r="7.5" fill="#fff"/></svg>' },
          { name: '360\u00B0 Camera', nameAr: '\u0643\u0627\u0645\u064A\u0631\u0627 \u0663\u0666\u0660\u00B0 \u0627\u0644\u0645\u062D\u064A\u0637\u064A\u0629', pkg: 'cam360', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#334155"/><circle cx="50" cy="50" r="28" fill="#7dd3fc"/><circle cx="50" cy="50" r="18" fill="#1e293b"/><circle cx="50" cy="50" r="8" fill="#bae6fd"/><path d="M24 38a34 34 0 0 1 52 0m0 24a34 34 0 0 1-52 0" fill="none" stroke="#bae6fd" stroke-width="4.5" stroke-linecap="round"/></svg>' },
          { name: 'Music Player', nameAr: '\u0645\u0634\u063A\u0644 \u0627\u0644\u0645\u0648\u0633\u064A\u0642\u0649', pkg: 'music', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><defs><linearGradient id="g_mus" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#f9a8d4"/><stop offset="100%" stop-color="#c4b5fd"/></linearGradient></defs><rect width="100" height="100" rx="22" fill="url(#g_mus)"/><circle cx="40" cy="64" r="9" fill="#fff"/><circle cx="66" cy="54" r="9" fill="#fff"/><path d="M49 64V32l26-7v29" fill="none" stroke="#fff" stroke-width="7" stroke-linecap="round"/></svg>' },
          { name: 'Google Maps', nameAr: '\u062E\u0631\u0627\u0626\u0637 \u062C\u0648\u062C\u0644', pkg: 'maps', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#f8fafc"/><path d="M28 22l22-7 22 7v56l-22-7-22 7z" fill="#e8eaed"/><path d="M50 15v56l22 7V22z" fill="#d2e3fc"/><path d="M50 30c-7.5 0-13.5 6-13.5 13.5 0 10.5 13.5 24.5 13.5 24.5s13.5-14 13.5-24.5C63.5 36 57.5 30 50 30z" fill="#fca5a5"/><circle cx="50" cy="43.5" r="5" fill="#93c5fd"/></svg>' },
          { name: 'Waze Navigation', nameAr: '\u0627\u0644\u0645\u0644\u0627\u062D\u0629 \u0648\u064A\u0632', pkg: 'com.waze', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#93c5fd"/><ellipse cx="50" cy="50" rx="30" ry="24" fill="#fff"/><circle cx="40" cy="46" r="4.5" fill="#334155"/><circle cx="60" cy="46" r="4.5" fill="#334155"/><path d="M44 55q6 6 12 0" fill="none" stroke="#334155" stroke-width="3.5" stroke-linecap="round"/><circle cx="34" cy="74" r="7" fill="#334155"/><circle cx="66" cy="74" r="7" fill="#334155"/></svg>' },
          { name: 'Spotify Music', nameAr: '\u0633\u0628\u0648\u062A\u064A\u0641\u0627\u064A', pkg: 'com.spotify.music', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#1e293b"/><circle cx="50" cy="50" r="38" fill="#86efac"/><path d="M30 42c13-3 27-2 40 4m-37 12c11-2 23-2 33 4m-30 11c9-2 18-1 26 3" fill="none" stroke="#1e293b" stroke-width="5.5" stroke-linecap="round"/></svg>' },
          { name: 'YouTube', nameAr: '\u064A\u0648\u062A\u064A\u0648\u0628', pkg: 'com.google.android.youtube', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#fca5a5"/><path d="M40 34l26 16-26 16z" fill="#ffffff"/></svg>' },
          { name: 'Radarbot', nameAr: '\u0643\u0627\u0634\u0641 \u0627\u0644\u0631\u0627\u062F\u0627\u0631', pkg: 'radar', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#7dd3fc"/><circle cx="50" cy="50" r="34" fill="none" stroke="#f0f9ff" stroke-width="4"/><path d="M54 24l-14 26h14l-6 26 18-30h-14z" fill="#fde68a"/></svg>' },
          { name: 'Video Player', nameAr: '\u0645\u0634\u063A\u0644 \u0627\u0644\u0641\u064A\u062F\u064A\u0648', pkg: 'video', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><defs><linearGradient id="g_vid" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#fdba74"/><stop offset="100%" stop-color="#fca5a5"/></linearGradient></defs><rect width="100" height="100" rx="22" fill="url(#g_vid)"/><circle cx="50" cy="50" r="32" fill="none" stroke="#fff" stroke-width="4.5"/><path d="M43 36l22 14-22 14z" fill="#fff"/></svg>' },
          { name: 'FM Radio', nameAr: '\u0631\u0627\u062F\u064A\u0648 \u0625\u0641 \u0625\u0645', pkg: 'radio', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><defs><linearGradient id="g_rd" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#fde68a"/><stop offset="100%" stop-color="#fdba74"/></linearGradient></defs><rect width="100" height="100" rx="22" fill="url(#g_rd)"/><circle cx="38" cy="56" r="15" fill="#334155"/><circle cx="68" cy="46" r="6.5" fill="#334155"/><circle cx="68" cy="64" r="6.5" fill="#334155"/><path d="M24 34l28-18" stroke="#fff" stroke-width="4.5" stroke-linecap="round"/></svg>' },
          { name: 'Bluetooth Phone', nameAr: '\u0647\u0627\u062A\u0641 \u0627\u0644\u0628\u0644\u0648\u062A\u0648\u062B', pkg: 'com.android.phone', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#86efac"/><path d="M33 30c2-2 5-2 7 0l5 7c2 2 1 5-1 7l-3 3c3 7 9 13 16 16l3-3c2-2 5-3 7-1l7 5c2 2 2 5 0 7-3 4-9 7-14 5-15-5-26-16-31-31-2-5 1-11 4-13z" fill="#fff"/></svg>' },
          { name: 'Carplay Link', nameAr: '\u0622\u0628\u0644 \u0643\u0627\u0631\u0628\u0644\u0627\u064A', pkg: 'com.zjinnova.zlink', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#1e293b"/><circle cx="34" cy="34" r="11" fill="#93c5fd"/><circle cx="66" cy="34" r="11" fill="#86efac"/><circle cx="34" cy="66" r="11" fill="#fca5a5"/><circle cx="66" cy="66" r="11" fill="#fde68a"/></svg>' },
          { name: 'Android Auto', nameAr: '\u0623\u0646\u062F\u0631\u0648\u064A\u062F \u0623\u0648\u062A\u0648', pkg: 'com.google.android.projection.gearhead', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><defs><linearGradient id="g_aa" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#93c5fd"/><stop offset="100%" stop-color="#7dd3fc"/></linearGradient></defs><rect width="100" height="100" rx="22" fill="url(#g_aa)"/><path d="M50 22L24 70l26-9 26 9z" fill="#ffffff"/></svg>' },
          { name: 'Dashcam Recorder', nameAr: '\u0643\u0627\u0645\u064A\u0631\u0627 \u0627\u0644\u062A\u0633\u062C\u064A\u0644', pkg: 'com.dongfeng.dashcam', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#334155"/><circle cx="50" cy="52" r="24" fill="#1e293b"/><circle cx="50" cy="52" r="15" fill="#475569"/><circle cx="50" cy="52" r="7.5" fill="#bae6fd"/><circle cx="74" cy="30" r="4.5" fill="#fca5a5"/></svg>' },
          { name: 'Tyre Pressure TPMS', nameAr: '\u0645\u0631\u0627\u0642\u0628\u0629 \u0636\u063A\u0637 \u0627\u0644\u0625\u0637\u0627\u0631\u0627\u062A', pkg: 'com.dongfeng.tpms', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><defs><linearGradient id="g_tp" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#86efac"/><stop offset="100%" stop-color="#6ee7b7"/></linearGradient></defs><rect width="100" height="100" rx="22" fill="url(#g_tp)"/><path d="M26 34c4-9 40-9 48 0 6 9 6 32 0 42-8 9-40 9-48 0" fill="none" stroke="#fff" stroke-width="5.5"/><circle cx="50" cy="64" r="3.5" fill="#fff"/><path d="M50 42v15" stroke="#fff" stroke-width="5.5" stroke-linecap="round"/></svg>' },
          { name: 'Voice Assistant', nameAr: '\u0627\u0644\u0645\u0633\u0627\u0639\u062F \u0627\u0644\u0635\u0648\u062A\u064A', pkg: 'com.dongfeng.voice', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><defs><linearGradient id="g_va" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#a5b4fc"/><stop offset="100%" stop-color="#d8b4fe"/></linearGradient></defs><rect width="100" height="100" rx="22" fill="url(#g_va)"/><circle cx="50" cy="50" r="32" fill="none" stroke="#fff" stroke-width="3"/><path d="M32 50h4m4-14v28m8-20v40m8-26v12m8-6h4" stroke="#fff" stroke-width="4.5" stroke-linecap="round"/></svg>' },
          { name: 'Sound Equalizer', nameAr: '\u0645\u0648\u0632\u0639 \u0627\u0644\u0635\u0648\u062A', pkg: 'com.dongfeng.eq', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><defs><linearGradient id="g_eq" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#7dd3fc"/><stop offset="100%" stop-color="#a5b4fc"/></linearGradient></defs><rect width="100" height="100" rx="22" fill="url(#g_eq)"/><path d="M28 70V40m22 30V26m22 44V48" stroke="#fff" stroke-width="7.5" stroke-linecap="round"/></svg>' },
          { name: 'Ambient Lighting', nameAr: '\u0627\u0644\u0625\u0636\u0627\u0621\u0629 \u0627\u0644\u0645\u062D\u064A\u0637\u064A\u0629', pkg: 'com.dongfeng.ambient', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><defs><linearGradient id="g_amb" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#fde68a"/><stop offset="100%" stop-color="#fdba74"/></linearGradient></defs><rect width="100" height="100" rx="22" fill="url(#g_amb)"/><circle cx="50" cy="44" r="17" fill="#fff"/><path d="M41 62h18m-14 6h10" stroke="#fff" stroke-width="4.5" stroke-linecap="round"/></svg>' },
          { name: 'File Manager', nameAr: '\u0645\u062F\u064A\u0631 \u0627\u0644\u0645\u0644\u0641\u0627\u062A', pkg: 'com.android.documentsui', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#93c5fd"/><path d="M26 36h20l6 8h22v26H26z" fill="#fff"/></svg>' },
          { name: 'Chrome Browser', nameAr: '\u0645\u062A\u0635\u0641\u062D \u0643\u0631\u0648\u0645', pkg: 'com.android.chrome', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#fff"/><circle cx="50" cy="50" r="32" fill="#fca5a5"/><circle cx="50" cy="50" r="18" fill="#93c5fd"/></svg>' },
          { name: 'Weather Forecast', nameAr: '\u0627\u0644\u0637\u0642\u0633 \u0648\u0627\u0644\u0645\u0646\u0627\u062E', pkg: 'com.dongfeng.weather', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#7dd3fc"/><circle cx="45" cy="45" r="14" fill="#fde68a"/><path d="M36 62h28a12 12 0 0 0 0-24 16 16 0 0 0-28 6z" fill="#fff"/></svg>' },
          { name: 'Clock & Alarms', nameAr: '\u0627\u0644\u0633\u0627\u0639\u0629 \u0648\u0627\u0644\u0645\u0646\u0628\u0647', pkg: 'com.android.deskclock', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#475569"/><circle cx="50" cy="50" r="30" fill="none" stroke="#fff" stroke-width="4"/><path d="M50 30v20l12 10" stroke="#fff" stroke-width="4" stroke-linecap="round"/></svg>' },
          { name: 'Gallery & Media', nameAr: '\u0645\u0639\u0631\u0636 \u0627\u0644\u0635\u0648\u0631', pkg: 'com.android.gallery3d', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#f9a8d4"/><circle cx="42" cy="42" r="8" fill="#fff"/><path d="M28 70l18-20 12 12 10-10 14 18z" fill="#fff"/></svg>' },
          { name: 'Calculator', nameAr: '\u0627\u0644\u0622\u0644\u0629 \u0627\u0644\u062D\u0627\u0633\u0628\u0629', pkg: 'com.android.calculator2', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#5eead4"/><path d="M35 35h10M35 65h10m0-5h-10M65 30v10m-5-5h10M65 65l6-6m-6 0l6 6" stroke="#1e293b" stroke-width="4" stroke-linecap="round"/></svg>' },
          { name: 'App Store', nameAr: '\u0645\u062A\u062C\u0631 \u0627\u0644\u062A\u0637\u0628\u064A\u0642\u0627\u062A', pkg: 'com.android.vending', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#fff"/><path d="M30 26l40 24-40 24z" fill="#7dd3fc"/><path d="M30 26l22 34-22 14z" fill="#86efac"/><path d="M52 60l18-10-18-10z" fill="#fde68a"/><path d="M30 26l22 22 18-10z" fill="#fca5a5"/></svg>' },
          { name: 'System Settings', nameAr: '\u0625\u0639\u062F\u0627\u062F\u0627\u062A \u0627\u0644\u0646\u0638\u0627\u0645', pkg: 'com.android.settings', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#475569"/><circle cx="50" cy="50" r="16" fill="#334155"/><path d="M50 18v10m0 44v10m-32-32h10m44 0h10m-13-23l-7 7m-30 30l-7 7m0-44l7 7m30 30l7 7" stroke="#cbd5e1" stroke-width="8" stroke-linecap="round"/></svg>' },
          { name: 'Device Care & RAM', nameAr: '\u062A\u0633\u0631\u064A\u0639 \u0648\u062A\u0646\u0638\u064A\u0641 \u0627\u0644\u0630\u0627\u0643\u0631\u0629', pkg: 'clean', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><defs><linearGradient id="g_cln" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#86efac"/><stop offset="100%" stop-color="#6ee7b7"/></linearGradient></defs><rect width="100" height="100" rx="22" fill="url(#g_cln)"/><path d="M50 28v20m0 24v-8m-20-16h20m24 0h-8" stroke="#fff" stroke-width="6" stroke-linecap="round"/></svg>' }
        ];
      }
      if (Array.isArray(apps) && !apps.some(a => a && a.pkg === 'com.titan.pip')) {
        apps.unshift({ name: 'Titan PiP', nameAr: '\u062A\u0642\u0633\u064A\u0645 \u0627\u0644\u0634\u0627\u0634\u0629 PiP', pkg: 'com.titan.pip', svg: '<svg viewBox="0 0 100 100" width="76" height="76"><rect width="100" height="100" rx="22" fill="#07171d"/><rect x="18" y="18" width="64" height="30" rx="8" fill="#00f0ff"/><rect x="18" y="54" width="29" height="28" rx="7" fill="#e0f2fe"/><rect x="53" y="54" width="29" height="28" rx="7" fill="#93c5fd"/></svg>' });
      }
      _cachedAvailableApps = apps;
      return apps;
    }

    function bindScrollSafeTap(element, callback) {
      let startX = 0;
      let startY = 0;
      let isScrolling = false;
      let touchStartTime = 0;

      element.addEventListener('touchstart', (e) => {
        if (e.touches && e.touches.length === 1) {
          startX = e.touches[0].clientX;
          startY = e.touches[0].clientY;
          isScrolling = false;
          touchStartTime = Date.now();
        }
      }, { passive: true });

      element.addEventListener('touchmove', (e) => {
        if (e.touches && e.touches.length === 1) {
          const dx = Math.abs(e.touches[0].clientX - startX);
          const dy = Math.abs(e.touches[0].clientY - startY);
          if (dx > 10 || dy > 10) {
            isScrolling = true;
          }
        }
      }, { passive: true });

      element.addEventListener('touchend', (e) => {
        if (!isScrolling && (Date.now() - touchStartTime < 500)) {
          callback();
        }
      });

      element.addEventListener('click', (e) => {
        e.stopPropagation();
        if (Date.now() - touchStartTime < 650) {
          return;
        }
        callback();
      });
    }

    function triggerNavBack() {
      const settingsModal = document.getElementById('settings-modal');
      if (settingsModal && settingsModal.style.display === 'flex') {
        closeSettings();
        return;
      }
      const sunroofModal = document.getElementById('sunroof-modal');
      if (sunroofModal && sunroofModal.style.display === 'block') {
        closeSunroofModal();
        return;
      }
      const tpmsModal = document.getElementById('tpms-modal');
      if (tpmsModal && tpmsModal.style.display === 'flex') {
        closeTpmsModal();
        return;
      }
      if (window.AndroidBridge && typeof window.AndroidBridge.dispatchSystemNav === 'function') {
        window.AndroidBridge.dispatchSystemNav('back');
      }
    }

    function triggerNavHome() {
      closeSettings();
      closeSunroofModal();
      closeTpmsModal();
      if (window.AndroidBridge && typeof window.AndroidBridge.dispatchSystemNav === 'function') {
        window.AndroidBridge.dispatchSystemNav('home');
      }
    }

    function toggleOverview() {
      if (window.AndroidBridge && typeof window.AndroidBridge.dispatchSystemNav === 'function') {
        window.AndroidBridge.dispatchSystemNav('recents');
      } else {
        showLauncherToast(state.lang === 'ar' ? '\u0627\u0644\u062A\u0637\u0628\u064A\u0642\u0627\u062A \u0627\u0644\u0623\u062E\u064A\u0631\u0629' : 'Recent Apps Overview', 1500);
      }
    }

    window.onCleanMemoryResult = function(res) {
      try {
        const parsed = (typeof res === 'string') ? JSON.parse(res) : res;
        showCleanMemoryToast(parsed);
      } catch (e) {}
    };

    function cleanAllAppsMemory() {
      if (window.AndroidBridge && typeof window.AndroidBridge.cleanMemory === 'function') {
        try {
          const res = JSON.parse(window.AndroidBridge.cleanMemory());
          if (res && res.async) return;
          showCleanMemoryToast(res);
          return;
        } catch (e) {}
      }
      showCleanMemoryToast(null);
    }

    function showCleanMemoryToast(res) {
      const ar = state.lang === 'ar';
      const ru = state.lang === 'ru';
      let ok = false;
      let freedMb = 0;
      let availMb = 0;
      let totalMb = 0;
      if (res && typeof res === 'object') {
        ok = !!(res && res.ok);
        try {


          freedMb = (res && res.freedMb > 0) ? Math.round(res.freedMb) : 0;
          availMb = (res && res.availMb > 0) ? res.availMb : 0;
          totalMb = (res && res.totalMb > 0) ? res.totalMb : 0;
        } catch (e) {}
      }
      const L = window.toLangDigits;
      const ramDetail = (totalMb > 0)
        ? (ar
            ? (' \u2022 \u0627\u0644\u0630\u0627\u0643\u0631\u0629 \u0627\u0644\u0645\u062A\u0627\u062D\u0629 ' + L((availMb / 1024).toFixed(1)) + ' / ' + L((totalMb / 1024).toFixed(1)) + ' \u062C\u064A\u062C\u0627')
            : (ru
                ? (' \u2022 \u0421\u0432\u043E\u0431\u043E\u0434\u043D\u043E ' + (availMb / 1024).toFixed(1) + ' / ' + (totalMb / 1024).toFixed(1) + ' \u0413\u0411')
                : (' \u2022 Free RAM ' + (availMb / 1024).toFixed(1) + ' GB / ' + (totalMb / 1024).toFixed(1) + ' GB')))
        : '';
      let msg;
      if (!window.AndroidBridge) {
        msg = ar
          ? '\u2713 \u062A\u0645 \u062A\u0646\u0638\u064A\u0641 \u0661\u0660\u0660 \u0645\u064A\u062C\u0627 \u2022 \u0627\u0644\u0630\u0627\u0643\u0631\u0629 \u0627\u0644\u0645\u062A\u0627\u062D\u0629 \u0661.\u0665 / \u0663.\u0660 \u062C\u064A\u062C\u0627 (\u0645\u0639\u0627\u064A\u0646\u0629)'
          : (ru
              ? '\u2713 \u041E\u0447\u0438\u0449\u0435\u043D\u043E 100 \u041C\u0411 \u2022 \u0421\u0432\u043E\u0431\u043E\u0434\u043D\u043E 1.5 / 3.0 \u0413\u0411 (\u043F\u0440\u0435\u0434\u043F\u0440.)'
              : '\u2713 Cleaned 100 MB \u2022 Free RAM 1.5 GB / 3.0 GB (preview)');
      } else if (!ok) {
        msg = ar ? '\u062A\u0639\u0630\u0651\u0631 \u062A\u0646\u0638\u064A\u0641 \u0627\u0644\u0630\u0627\u0643\u0631\u0629 \u0627\u0644\u0622\u0646'
          : (ru ? '\u041D\u0435 \u0443\u0434\u0430\u043B\u043E\u0441\u044C \u043E\u0447\u0438\u0441\u0442\u0438\u0442\u044C \u043F\u0430\u043C\u044F\u0442\u044C' : "Couldn't free memory right now");
      } else if (freedMb > 0) {
        msg = ar
          ? ('\u2713 \u062A\u0645 \u062A\u0646\u0638\u064A\u0641 ' + L(freedMb) + ' \u0645\u064A\u062C\u0627' + ramDetail)
          : (ru
              ? ('\u2713 \u041E\u0447\u0438\u0449\u0435\u043D\u043E ' + freedMb + ' \u041C\u0411' + ramDetail)
              : ('\u2713 Cleaned ' + freedMb + ' MB' + ramDetail));
      } else {
        msg = (ar ? '\u2713 \u062A\u0645 \u062A\u0646\u0638\u064A\u0641 \u0627\u0644\u062A\u0637\u0628\u064A\u0642\u0627\u062A'
          : (ru ? '\u2713 \u041F\u0440\u0438\u043B\u043E\u0436\u0435\u043D\u0438\u044F \u0437\u0430\u043A\u0440\u044B\u0442\u044B' : '\u2713 Background Apps Closed')) + ramDetail;
      }
      showLauncherToast(msg, 3400);
    }

    function getRamExcludedPkgs() {
      try {
        const raw = (window.AndroidBridge && window.AndroidBridge.getRamCleanExcludedApps)
          ? window.AndroidBridge.getRamCleanExcludedApps()
          : localStorage.getItem('shine_ram_excluded_apps');
        const arr = raw ? JSON.parse(raw) : [];
        return Array.isArray(arr) ? arr.filter(Boolean) : [];
      } catch (e) { return []; }
    }

    function saveRamExcludedPkgs(pkgs) {
      const json = JSON.stringify(pkgs);
      try { localStorage.setItem('shine_ram_excluded_apps', json); } catch (e) {}
      if (window.AndroidBridge && window.AndroidBridge.setRamCleanExcludedApps) {
        try { window.AndroidBridge.setRamCleanExcludedApps(json); } catch (e) {}
      }
    }

    function renderRamExcludeList() {
      const list = document.getElementById('ram-exclude-list');
      if (!list) return;
      const excluded = new Set(getRamExcludedPkgs());
      const lang = (state.lang === 'ar' || state.lang === 'ru') ? state.lang : 'en';
      const skip = { vehicle: true, clean: true, 'com.titan.pip': true };
      const apps = getAllAvailableApps().filter(function (a) { return a && a.pkg && !skip[a.pkg]; });
      list.textContent = '';
      apps.forEach(function (app) {
        const checked = excluded.has(app.pkg);
        const row = document.createElement('div');
        row.className = 'ram-exclude-item' + (checked ? ' checked' : '');
        row.onclick = function () { toggleRamExcludedApp(app.pkg); };
        row.setAttribute('role', 'checkbox');
        row.setAttribute('aria-checked', checked ? 'true' : 'false');
        const info = document.createElement('div');
        const nameEl = document.createElement('div');
        nameEl.className = 'ram-exclude-name';
        nameEl.textContent = appNameForLang(app, lang);
        const pkgEl = document.createElement('div');
        pkgEl.className = 'ram-exclude-pkg';
        pkgEl.textContent = app.pkg;
        info.appendChild(nameEl);
        info.appendChild(pkgEl);
        const chk = document.createElement('input');
        chk.type = 'checkbox';
        chk.checked = checked;
        chk.style.width = '22px';
        chk.style.height = '22px';
        chk.style.pointerEvents = 'none';
        row.appendChild(info);
        row.appendChild(chk);
        list.appendChild(row);
      });
    }

    function toggleRamExcludedApp(pkg) {
      const pkgs = getRamExcludedPkgs();
      const idx = pkgs.indexOf(pkg);
      if (idx === -1) pkgs.push(pkg);
      else pkgs.splice(idx, 1);
      saveRamExcludedPkgs(pkgs);
      renderRamExcludeList();
    }

    function openRamExcludeModal() {
      const modal = document.getElementById('ram-exclude-modal');
      if (!modal) return;
      renderRamExcludeList();
      modal.style.display = 'flex';
    }
    window.openRamExcludeModal = openRamExcludeModal;

    function closeRamExcludeModal(e) {
      if (!e || e.target.id === 'ram-exclude-modal') {
        const modal = document.getElementById('ram-exclude-modal');
        if (modal) modal.style.display = 'none';
      }
    }
    window.closeRamExcludeModal = closeRamExcludeModal;

    // Back button handler for Android Home Launcher
    window.onLauncherBackPressed = function() {
      const swOv = document.getElementById('sw-studio-overlay');
      if (swOv && swOv.classList.contains('active') && typeof window.closeShineWaveStudio === 'function') {
        window.closeShineWaveStudio();
        return;
      }
      closeQuickAppModal();
      closeCreditsModal();
      closeRamExcludeModal();
      closeWeatherForecastModal();
      closeSettings();
      closeFuelWarning();
      closeTripModal();
      closeRestoreConfirm();
      closeTpmsResetConfirm();
      closeTpmsModal();
      closeSunroofModal();
      if (typeof window.closeConnectivityModal === 'function') window.closeConnectivityModal(); if (typeof window.closeShineWaveStudio === 'function') window.closeShineWaveStudio();
    };

    
    /* ========================================================
       7. CUSTOMIZABLE QUICK APPS DECK (5 Slots + Real Logos)
       ======================================================== */
    const DEFAULT_QUICK_SLOTS = [
      { empty: true },
      { empty: true },
      { empty: true },
      { empty: true },
      { empty: true }
    ];

    let currentEditingSlot = -1;

    function getQuickAppSlots() {
      try {
        const saved = localStorage.getItem('shine_quick_apps_slots_v3');
        if (saved) {
          const parsed = JSON.parse(saved);
          if (Array.isArray(parsed) && parsed.length === 5) return parsed;
        }
      } catch (e) {}
      return DEFAULT_QUICK_SLOTS.slice();
    }

    function saveQuickAppSlots(slots) {
      try {
        localStorage.setItem('shine_quick_apps_slots_v3', JSON.stringify(slots));
      } catch (e) {}
    }

    function renderQuickAppsDeck() {
      const deck = document.getElementById('quick-apps-deck');
      if (!deck) return;
      const slots = getQuickAppSlots();
      const allApps = getAllAvailableApps();
      const lang = (typeof state !== 'undefined' && state.lang) || document.documentElement.lang || 'en';

      deck.innerHTML = '';
      slots.forEach((slot, index) => {
        const tile = document.createElement('div');
        tile.className = 'quick-app-tile';
        tile.dataset.slot = index;

        const isEmpty = !slot || slot.empty || !slot.pkg;

        if (isEmpty) {
          tile.innerHTML = `
            <div class="quick-app-plus-wrap">
              <svg viewBox="0 0 24 24" fill="none" stroke="#ffffff" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round">
                <line x1="12" y1="5" x2="12" y2="19"></line>
                <line x1="5" y1="12" x2="19" y2="12"></line>
              </svg>
            </div>
          `;

          let sx = 0, sy = 0;
          let moved = false;
          let cancelled = false;
          let lastTouchTime = 0;

          tile.addEventListener('touchstart', (e) => {
            moved = false;
            cancelled = false;
            lastTouchTime = Date.now();
            if (e.touches && e.touches[0]) {
              sx = e.touches[0].clientX;
              sy = e.touches[0].clientY;
            }
          }, { passive: true });

          tile.addEventListener('touchmove', (e) => {
            if (moved || !e.touches || !e.touches[0]) return;
            if (Math.abs(e.touches[0].clientX - sx) > 10 || Math.abs(e.touches[0].clientY - sy) > 10) {
              moved = true;
            }
          }, { passive: true });

          const cancelEmpty = () => { cancelled = true; };
          tile.addEventListener('touchcancel', cancelEmpty, { passive: true });
          tile.addEventListener('pointercancel', cancelEmpty, { passive: true });

          tile.addEventListener('touchend', (e) => {
            lastTouchTime = Date.now();
            if (!moved && !cancelled) {
              if (e.cancelable) e.preventDefault();
              e.stopPropagation();
              openQuickAppPicker(index);
            }
          }, { passive: false });

          tile.onclick = (e) => {
            if (Date.now() - lastTouchTime < 600) {
              if (e && e.cancelable) e.preventDefault();
              if (e) e.stopPropagation();
              return;
            }
            if (e) e.stopPropagation();
            if (e && e.cancelable) e.preventDefault();
            openQuickAppPicker(index);
          };
        } else {
          let matched = allApps.find(a => a && a.pkg && (
            a.pkg.toLowerCase() === (slot.pkg || '').toLowerCase() ||
            a.pkg.toLowerCase().includes((slot.key || '').toLowerCase())
          ));

          let iconHtml = '';
          const labelSource = {
            name: slot.name || (matched && matched.name) || slot.pkg || 'App',
            nameAr: slot.nameAr || (matched && matched.nameAr) || '',
            nameRu: slot.nameRu || (matched && matched.nameRu) || '',
            pkg: slot.pkg || slot.key || (matched && matched.pkg) || '',
            key: slot.key || slot.pkg || (matched && matched.pkg) || ''
          };
          let label = appNameForLang(labelSource, lang);
          tile.title = label;
          tile.setAttribute('aria-label', label);

          if (matched && matched.icon && matched.icon.startsWith('data:image')) {
            iconHtml = `<img class="quick-app-icon-img" src="${matched.icon}" alt="${escapeHtml(label)}" />`;
          } else if (matched && matched.svg) {
            iconHtml = matched.svg;
          } else {
            iconHtml = getOfficialAppSvg(slot.key || slot.pkg || '');
          }

          tile.innerHTML = `
            <div class="quick-app-icon-wrap">${iconHtml}</div>
            <span class="quick-app-label" title="${escapeHtml(label)}">${escapeHtml(label)}</span>
          `;

          let pressTimer = null;
          let isLongPress = false;
          let wasMoved = false;
          let wasCancelled = false;
          let lastTouchTime = 0;
          let startX = 0, startY = 0;

          const clearPress = () => {
            if (pressTimer) {
              clearTimeout(pressTimer);
              pressTimer = null;
            }
          };

          tile.addEventListener('touchstart', (e) => {
            isLongPress = false;
            wasMoved = false;
            wasCancelled = false;
            lastTouchTime = Date.now();
            clearPress();
            if (e.touches && e.touches[0]) {
              startX = e.touches[0].clientX;
              startY = e.touches[0].clientY;
            }
            pressTimer = setTimeout(() => {
              pressTimer = null;
              if (!wasMoved && !wasCancelled) {
                isLongPress = true;
                openQuickAppPicker(index);
              }
            }, 600);
          }, { passive: true });

          tile.addEventListener('touchmove', (e) => {
            if (e.touches && e.touches[0]) {
              const dx = Math.abs(e.touches[0].clientX - startX);
              const dy = Math.abs(e.touches[0].clientY - startY);
              if (dx > 10 || dy > 10) {
                wasMoved = true;
                clearPress();
              }
            }
          }, { passive: true });

          const onCancelTile = () => {
            wasCancelled = true;
            clearPress();
          };
          tile.addEventListener('touchcancel', onCancelTile, { passive: true });
          tile.addEventListener('pointercancel', onCancelTile, { passive: true });

          tile.addEventListener('touchend', (e) => {
            lastTouchTime = Date.now();
            clearPress();
            if (!isLongPress && !wasMoved && !wasCancelled) {
              if (e.cancelable) e.preventDefault();
              e.stopPropagation();
              launchDockApp(slot.pkg || slot.key);
            }
          }, { passive: false });

          tile.addEventListener('click', (e) => {
            if (Date.now() - lastTouchTime < 600) {
              if (e && e.cancelable) e.preventDefault();
              return;
            }
            if (!isLongPress && !wasMoved && !wasCancelled) {
              launchDockApp(slot.pkg || slot.key);
            }
          });

          tile.addEventListener('contextmenu', (e) => {
            e.preventDefault();
            if (!wasMoved && !wasCancelled && !isLongPress) {
              isLongPress = true;
              clearPress();
              openQuickAppPicker(index);
            }
          });
        }

        deck.appendChild(tile);
      });
    }

    function getOfficialAppSvg(key) {
      const k = (key || '').toLowerCase();
      if (k.includes('pip')) {
        return '<svg viewBox="0 0 100 100" width="56" height="56"><rect width="100" height="100" rx="22" fill="#07171d"/><rect x="18" y="18" width="64" height="30" rx="8" fill="#00f0ff"/><rect x="18" y="54" width="29" height="28" rx="7" fill="#e0f2fe"/><rect x="53" y="54" width="29" height="28" rx="7" fill="#93c5fd"/></svg>';
      }
      if (k.includes('maps') || k.includes('map')) {
        return '<svg viewBox="0 0 100 100" width="56" height="56"><path d="M50 10C33.4 10 20 23.4 20 40c0 22.5 30 50 30 50s30-27.5 30-50c0-16.6-13.4-30-30-30z" fill="#fca5a5"/><path d="M50 26c-7.7 0-14 6.3-14 14s6.3 14 14 14 14-6.3 14-14-6.3-14-14-14z" fill="#ffffff"/><circle cx="50" cy="40" r="8" fill="#93c5fd"/></svg>';
      }
      if (k.includes('radar')) {
        return '<svg viewBox="0 0 100 100" width="56" height="56"><circle cx="50" cy="50" r="44" fill="none" stroke="#a5f3fc" stroke-width="3" opacity="0.45"/><circle cx="50" cy="50" r="32" fill="none" stroke="#a5f3fc" stroke-width="3.5" opacity="0.75"/><circle cx="50" cy="50" r="19" fill="none" stroke="#a5f3fc" stroke-width="4"/><circle cx="50" cy="50" r="5" fill="#a5f3fc"/><path d="M57 14l-22 36h19l-9 36 28-42H53z" fill="#fde68a" filter="drop-shadow(0 0 6px rgba(253, 230, 138, 0.7))"/></svg>';
      }
      if (k.includes('vlc') || k.includes('video')) {
        return '<svg viewBox="0 0 100 100" width="56" height="56"><ellipse cx="50" cy="85" rx="38" ry="9" fill="#fdba74"/><ellipse cx="50" cy="82" rx="32" ry="7" fill="#fed7aa"/><path d="M26 82 L33 66 L67 66 L74 82 Z" fill="#fdba74"/><path d="M33 66 L38 52 L62 52 L67 66 Z" fill="#ffffff"/><path d="M38 52 L42 38 L58 38 L62 52 Z" fill="#fdba74"/><path d="M42 38 L45 26 L55 26 L58 38 Z" fill="#ffffff"/><path d="M45 26 L48 14 C48.8 11.5 51.2 11.5 52 14 L55 26 Z" fill="#fdba74"/><ellipse cx="50" cy="14" rx="3.5" ry="2" fill="#fed7aa"/></svg>';
      }
      if (k.includes('file') || k.includes('document')) {
        return '<svg viewBox="0 0 100 100" width="56" height="56"><path d="M14 26c0-4.5 3.5-8 8-8h22l8 8h34c4.5 0 8 3.5 8 8v38c0 4.5-3.5 8-8 8H22c-4.5 0-8-3.5-8-8V26z" fill="#93c5fd"/><rect x="28" y="28" width="44" height="28" rx="4" fill="#ffffff" opacity="0.95"/><line x1="36" y1="36" x2="64" y2="36" stroke="#7dd3fc" stroke-width="3.5" stroke-linecap="round"/><line x1="36" y1="44" x2="56" y2="44" stroke="#7dd3fc" stroke-width="3.5" stroke-linecap="round"/><path d="M10 42c0-3.5 3-6.5 6.5-6.5h67c3.5 0 6.5 3 6.5 6.5v24c0 4.5-3.5 8-8 8H18c-4.5 0-8-3.5-8-8V42z" fill="#60a5fa"/></svg>';
      }
      if (k.includes('youtube')) {
        return '<svg viewBox="0 0 100 100" width="56" height="56"><path d="M92 33c-1-4-4.2-7.2-8.2-8.2C76.5 22.5 50 22.5 50 22.5s-26.5 0-33.8 2.3c-4 1-7.2 4.2-8.2 8.2C5.7 40.3 5.7 50 5.7 50s0 9.7 2.3 17c1 4 4.2 7.2 8.2 8.2C23.5 77.5 50 77.5 50 77.5s26.5 0 33.8-2.3c4-1 7.2-4.2 8.2-8.2 2.3-7.3 2.3-17 2.3-17s0-9.7-2.3-17z" fill="#fca5a5"/><polygon points="42,37 66,50 42,63" fill="#ffffff"/></svg>';
      }
      return '<svg viewBox="0 0 100 100" width="56" height="56"><circle cx="50" cy="50" r="38" fill="none" stroke="#bae6fd" stroke-width="4" opacity="0.65"/><rect x="36" y="36" width="28" height="28" rx="6" fill="#bae6fd"/></svg>';
    }

    function appNameForLang(app, lang) {
      app = app || {};
      var rawLabel = app.name || app.pkg || 'App';
      if (lang === 'ar' && app.nameAr) rawLabel = app.nameAr;
      if (lang === 'ru' && app.nameRu) rawLabel = app.nameRu;
      return window.localizeAppName(app.pkg || app.key, rawLabel, lang);
    }

    function renderQuickAppGrid(list, langInput) {
      const grid = document.getElementById('quick-app-picker-grid');
      if (!grid) return;
      var lang;
      if (langInput === true) lang = 'ar';
      else if (langInput === false) lang = (state.lang === 'ar') ? 'en' : (state.lang || 'en');
      else if (langInput === 'ar' || langInput === 'en' || langInput === 'ru') lang = langInput;
      else lang = (typeof state !== 'undefined' && state.lang) || document.documentElement.lang || 'en';
      if (lang !== 'ar' && lang !== 'en' && lang !== 'ru') lang = 'en';

      grid.innerHTML = '';
      (list || []).forEach(app => {
        const item = document.createElement('div');
        item.className = 'picker-app-item';

        let iconHtml = '';
        const appLabel = appNameForLang(app, lang);
        if (app.icon && app.icon.startsWith('data:image')) {
          iconHtml = `<img class="picker-app-icon" src="${app.icon}" alt="${escapeHtml(appLabel)}" />`;
        } else if (app.svg) {
          iconHtml = app.svg;
        } else {
          iconHtml = getOfficialAppSvg(app.pkg || app.name);
        }

        item.title = appLabel;
        item.setAttribute('aria-label', appLabel);
        item.innerHTML = `
          ${iconHtml}
          <span class="picker-app-name" title="${escapeHtml(appLabel)}">${escapeHtml(appLabel)}</span>
        `;

        item.addEventListener('click', () => {
          selectAppForSlot(currentEditingSlot, app);
        });

        grid.appendChild(item);
      });

      if (!(list || []).length) {
        const empty = document.createElement('div');
        empty.className = 'picker-app-empty';
        empty.textContent = (I18N[lang] || I18N['en'] || {})['quick-apps-empty'] || '';
        if (empty.textContent) grid.appendChild(empty);
      }
    }

    function filterQuickApps(query) {
      const source = _quickAppsSource || [];
      const q = String(query || '').trim().toLowerCase();
      if (!q) return source.slice();
      var lang = (typeof state !== 'undefined' && state.lang) || 'en';
      return source.filter(function (a) {
        if (!a) return false;
        const haystack = [
          a.name || '', a.nameAr || '', a.nameRu || '', a.pkg || a.key || '',
          appNameForLang(a, 'ar'), appNameForLang(a, 'en'), appNameForLang(a, 'ru')
        ].join(' ').toLowerCase();
        return haystack.indexOf(q) >= 0;
      });
    }

    function renderQuickAppPicker() {
      const modal = document.getElementById('quick-app-select-modal');
      if (!modal || modal.style.display !== 'flex') return;
      var lang = (typeof state !== 'undefined' && state.lang) || document.documentElement.lang || 'en';
      if (lang !== 'ar' && lang !== 'en' && lang !== 'ru') lang = 'en';
      const dict = I18N[lang] || I18N['en'] || {};
      const titleEl = document.getElementById('quick-app-modal-title');
      const searchInput = document.getElementById('quick-app-search-input');
      if (titleEl) titleEl.textContent = dict['quick-app-modal-title'] || 'Choose Application';
      if (searchInput) searchInput.placeholder = dict['quick-search-ph'] || 'Search apps…';
      renderQuickAppGrid(filterQuickApps(searchInput ? searchInput.value : ''), lang);
    }

    function openQuickAppPicker(slotIndex) {
      currentEditingSlot = slotIndex;
      const modal = document.getElementById('quick-app-select-modal');
      const grid = document.getElementById('quick-app-picker-grid');
      const searchInput = document.getElementById('quick-app-search-input');
      if (!modal || !grid) return;

      const allApps = getAllAvailableApps();
      _quickAppsSource = allApps;
      if (searchInput) {
        searchInput.value = '';
        if (!searchInput.getAttribute('data-quick-search-bound')) {
          searchInput.setAttribute('data-quick-search-bound', '1');
          searchInput.addEventListener('input', renderQuickAppPicker);
        }
      }

      modal.style.display = 'flex';
      renderQuickAppPicker();
      requestRender();
    }

    function selectAppForSlot(slotIndex, app) {
      if (slotIndex < 0 || slotIndex >= 5) return;
      const slots = getQuickAppSlots();
      var lang = (typeof state !== 'undefined' && state.lang) || document.documentElement.lang || 'en';
      if (lang !== 'ar' && lang !== 'en' && lang !== 'ru') lang = 'en';
      const cleanNameEn = window.localizeAppName(app.pkg, app.name, 'en');
      const cleanNameAr = window.localizeAppName(app.pkg, app.nameAr || app.name, 'ar');
      const cleanNameRu = window.localizeAppName(app.pkg, app.nameRu || app.name, 'ru');
      slots[slotIndex] = {
        empty: false,
        id: app.pkg || app.name,
        name: cleanNameEn,
        nameAr: cleanNameAr,
        nameRu: cleanNameRu,
        pkg: app.pkg,
        key: app.pkg
      };
      saveQuickAppSlots(slots);
      closeQuickAppModal();
      renderQuickAppsDeck();
      const selectedName = appNameForLang(app, lang);
      var msg;
      if (lang === 'ar') msg = '✓ تم تخصيص الخانة ' + window.toLangDigits(slotIndex + 1) + ': ' + selectedName;
      else if (lang === 'ru') msg = '✓ Ячейка ' + (slotIndex + 1) + ' обновлена: ' + selectedName;
      else msg = '✓ Slot ' + (slotIndex + 1) + ' updated: ' + selectedName;
      showLauncherToast(msg, 2400);
    }

    function closeQuickAppModal(e) {
      const modal = document.getElementById('quick-app-select-modal');
      if (!modal) return;
      if (!e || e.target === modal) {
        modal.style.display = 'none';
        currentEditingSlot = -1;
        requestRender();
      }
    }
    window.closeQuickAppModal = closeQuickAppModal;
    window.openQuickAppPicker = openQuickAppPicker;
    window.renderQuickAppsDeck = renderQuickAppsDeck;
    window.renderQuickAppPicker = renderQuickAppPicker;
/* ========================================================
       SETTINGS MODAL & PERSISTENCE
       ======================================================== */
    function refreshVersionBadge() {
      const badge = document.getElementById('lbl-current-version');
      if (!badge) return;
      let ver = '2.2.1';
      if (window.AndroidBridge && typeof window.AndroidBridge.getAppVersionName === 'function') {
        try {
          const v = window.AndroidBridge.getAppVersionName();
          if (v) ver = String(v).trim();
        } catch (e) {}
      }
      const d = I18N[state.lang] || I18N['en'];
      const tpl = d['current_ver_tpl'] || 'Current v{v}';
      badge.textContent = tpl.replace('{v}', window.toLangDigits(ver));
    }
    window.refreshVersionBadge = refreshVersionBadge;

    /* ========================================================
       SETTINGS ACCORDION — expand / collapse cards with extras
       Cards listed below are collapsed by default; state persists
       in localStorage. Master switches hide the chevron and force
       the card collapsed while off.
       ======================================================== */
    var SETTINGS_EXPANDERS = [
      { labelId: 'lbl-bg-3d', key: 'bg3d' },
      { labelId: 'lbl-bg-wp', key: 'bgwp' },
      { labelId: 'lbl-weather', key: 'weather' },
      { labelId: 'lbl-fuel-warn', key: 'fuel' },
      { labelId: 'lbl-tyre-warn', key: 'tyre' },
      { labelId: 'lbl-speed-alert', key: 'speed' }
    ];
    function titanGetExpanderCard(labelId) {
      var el = document.getElementById(labelId);
      if (!el) return null;
      return el.closest('.lock-control-card.win11-expander');
    }
    function titanReadExpanderState(key, fallback) {
      try {
        var o = JSON.parse(localStorage.getItem('titan.settings.expanders.v1') || '{}');
        return (o && o[key] === true);
      } catch (e) { return fallback === true; }
    }
    function titanWriteExpanderState(key, open) {
      try {
        var o = JSON.parse(localStorage.getItem('titan.settings.expanders.v1') || '{}');
        if (!o || typeof o !== 'object') o = {};
        o[key] = (open === true);
        localStorage.setItem('titan.settings.expanders.v1', JSON.stringify(o));
      } catch (e) {}
    }
    function titanSetExpanderAria(card, open) {
      var head = card ? card.querySelector(':scope > .win11-expander-head') : null;
      if (head) head.setAttribute('aria-expanded', open ? 'true' : 'false');
      var chev = head ? head.querySelector('.win11-expander-chev') : null;
      if (chev) chev.setAttribute('aria-expanded', open ? 'true' : 'false');
    }
    function titanApplyExpanderState(card, open) {
      if (!card) return;
      card.classList.toggle('open', !!open);
      titanSetExpanderAria(card, open);
    }
    function titanSyncMasterExpander(card, key, masterOn) {
      if (!card) return false;
      card.classList.toggle('master-off', !masterOn);
      var head = card.querySelector(':scope > .win11-expander-head');
      var chevron = head ? head.querySelector('.win11-expander-chev') : null;
      if (chevron) chevron.style.display = masterOn ? '' : 'none';
      var open = masterOn ? titanReadExpanderState(key, false) : false;
      card.classList.toggle('open', open);
      titanSetExpanderAria(card, open);
      if (key) titanWriteExpanderState(key, open);
      return open;
    }
    function initSettingsExpanders() {
      SETTINGS_EXPANDERS.forEach(function (def) {
        var card = titanGetExpanderCard(def.labelId);
        if (!card) return;
        var head = card.querySelector(':scope > .win11-expander-head');
        if (!head) return;
        head.addEventListener('click', function (e) {
          if (card.classList.contains('master-off')) return;
          var t = e.target;
          if (t && t.closest) {
            if (t.closest('button') || t.closest('input') || t.closest('select') || t.closest('textarea') || t.closest('label') || t.closest('.switch') || t.closest('.settings-btn') || t.closest('.fuel-step-btn') || t.closest('.speed-pill-btn') || t.closest('.tz-pill-btn')) return;
          }
          var open = !card.classList.contains('open');
          card.classList.toggle('open', open);
          titanSetExpanderAria(card, open);
          if (def.key) titanWriteExpanderState(def.key, open);
        });
        var masterChk = head.querySelector('.switch input[type="checkbox"]');
        var chev = head.querySelector('.win11-expander-chev');
        if (masterChk) {
          var syncMasterState = function () {
            var isOn = !!masterChk.checked;
            card.classList.toggle('master-off', !isOn);
            if (chev) chev.style.display = isOn ? '' : 'none';
          };
          syncMasterState();
          masterChk.addEventListener('change', syncMasterState);
        }
        titanApplyExpanderState(card, titanReadExpanderState(def.key, false));
      });
    }
    window.initSettingsExpanders = initSettingsExpanders;

    /* ========================================================
       ACCORDION HEADER SUMMARIES — current value while collapsed
       ======================================================== */
    function titanSetExpanderSummary(id, text) {
      var el = document.getElementById(id);
      if (!el) return;
      el.textContent = text || '';
      el.style.display = text ? '' : 'none';
    }
    function titanUpdateExpanderSummaries() {
      var d = I18N[state.lang] || I18N['en'];
      var sep = ' · ';
      var L = function (n) {
        return (typeof window.toLangDigits === 'function') ? window.toLangDigits(n) : String(n);
      };
      var off = d['sum_off'] || 'Off';
      var on = d['sum_on'] || 'On';
      var bgMode = (typeof bg3dMode === 'string') ? bg3dMode : 'dark';
      var wpMode = (typeof wpBgMode === 'string') ? wpBgMode : 'same';

      var bgKey = bgMode === 'light' ? 'bgmode_light'
                : bgMode === 'auto' ? 'bgmode_auto' : 'bgmode_dark';
      titanSetExpanderSummary('sum-bg-3d', d[bgKey] || bgMode);

      var wpKey = wpMode === 'same' ? 'bgmode_same'
                : wpMode === 'image' ? 'bgmode_image'
                : wpMode === 'light' ? 'bgmode_light'
                : wpMode === 'auto' ? 'bgmode_auto' : 'bgmode_dark';
      var wpText = d[wpKey] || wpMode;
      if (wpMode === 'image' && wpWallName) wpText += sep + wpWallName;
      titanSetExpanderSummary('sum-bg-wp', wpText);

      var wcfg = (typeof weatherConfig === 'function') ? weatherConfig() : {};
      var weatherText;
      if (!wcfg.enabled) weatherText = off;
      else if (wcfg.city && wcfg.city.label) weatherText = wcfg.city.label;
      else weatherText = d['sum_weather_nocity'] || 'Choose a city';
      titanSetExpanderSummary('sum-weather', weatherText);

      var levels = (typeof fuelWarnLevels !== 'undefined' && Array.isArray(fuelWarnLevels))
        ? fuelWarnLevels : [25, 15];
      var chkFuel = document.getElementById('chk-fuel-warn');
      var fuelOn = chkFuel ? chkFuel.checked : true;
      var pct = (state.lang === 'ar') ? '\u066A' : '%';
      titanSetExpanderSummary('sum-fuel', fuelOn
        ? (L(levels[0]) + pct + ' / ' + L(levels[1]) + pct)
        : off);

      var chkTyre = document.getElementById('chk-tyre-warn');
      var chkTyreVoice = document.getElementById('chk-tyre-voice');
      var tyreOn = chkTyre ? chkTyre.checked : true;
      var tyreVoice = chkTyreVoice ? chkTyreVoice.checked : true;
      titanSetExpanderSummary('sum-tyre', tyreOn
        ? (on + sep + (tyreVoice ? (d['sum_voice_on'] || 'Voice on') : (d['sum_voice_off'] || 'Voice off')))
        : off);

      var chkSpeed = document.getElementById('chk-speed-alert');
      var speedOn = chkSpeed ? chkSpeed.checked : false;
      var limit = (typeof speedAlertLimit === 'number') ? speedAlertLimit : 120;
      var mode = (typeof speedAlertMode === 'string') ? speedAlertMode : 'fixed';
      var speedText;
      if (!speedOn) speedText = off;
      else if (mode === 'adaptive') speedText = d['sum_speed_road'] || 'Road limit (radar)';
      else speedText = L(limit) + ' ' + (d['speed_unit'] || 'km/h') + sep + (d['sum_speed_fixed'] || 'Fixed limit');
      titanSetExpanderSummary('sum-speed', speedText);
    }
    window.titanUpdateExpanderSummaries = titanUpdateExpanderSummaries;

    function overlayPermissionGrantedJs() {
      return (window.AndroidBridge && typeof window.AndroidBridge.isOverlayPermissionGranted === 'function')
        ? !!window.AndroidBridge.isOverlayPermissionGranted() : true;
    }
    function refreshOverlayPermissionUi() {
      const dict = I18N[state.lang] || I18N['en'];
      const status = document.getElementById('overlay-perm-status');
      const btn = document.getElementById('btn-overlay-perm-allow');
      const granted = overlayPermissionGrantedJs();
      if (status) {
        status.innerText = granted
          ? (dict['overlay_perm_allowed'] || 'Allowed')
          : (dict['overlay_perm_not_allowed'] || 'Not allowed');
      }
      if (btn) {
        btn.innerText = dict['btn-overlay-perm-allow'] || 'Allow';
        btn.style.display = granted ? 'none' : '';
      }
    }
    function requestOverlayPermissionFromSettings() {
      if (window.AndroidBridge && typeof window.AndroidBridge.requestOverlayPermission === 'function') {
        try { window.AndroidBridge.requestOverlayPermission(); } catch (e) {}
      }
      setTimeout(refreshOverlayPermissionUi, 1200);
    }
    // One-time hint when a safety alert is switched on without overlay permission.
    function titanMaybeShowOverlayHint() {
      if (overlayPermissionGrantedJs()) return;
      try {
        if (localStorage.getItem('titan.overlayHintShown.v1') === '1') return;
        localStorage.setItem('titan.overlayHintShown.v1', '1');
      } catch (e) {}
      const dict = I18N[state.lang] || I18N['en'];
      // Keep the hint on screen: the enable toggle also schedules an auto-save
      // toast 600 ms later, which would otherwise replace this longer message.
      titanSuppressAutoSaveToastUntil = Date.now() + 6200;
      if (typeof showLauncherToast === 'function') {
        showLauncherToast(dict['overlay_perm_hint'] || 'Allow display over other apps so safety alerts can appear above navigation and music.', 5600);
      }
      refreshOverlayPermissionUi();
    }
    window.refreshOverlayPermissionUi = refreshOverlayPermissionUi;
    window.requestOverlayPermissionFromSettings = requestOverlayPermissionFromSettings;
    window.titanMaybeShowOverlayHint = titanMaybeShowOverlayHint;
    window.addEventListener('focus', function () {
      setTimeout(refreshOverlayPermissionUi, 300);
    });

    function openSettings() {
      refreshVersionBadge();
      refreshOverlayPermissionUi();
      if (typeof window.titanUpdateExpanderSummaries === 'function') window.titanUpdateExpanderSummaries();
      if (typeof window.refreshWidgetPagesUi === 'function') window.refreshWidgetPagesUi();
      if (typeof renderWeatherSettings === 'function') renderWeatherSettings();
      if (typeof syncSc360ThresholdRows === 'function') syncSc360ThresholdRows();
      const modal = document.getElementById('settings-modal');
      if (modal) modal.style.display = 'flex';
      if (typeof window.setCar3DFrozen === 'function') {
        window.setCar3DFrozen(true);
      }
    }

    function closeSettings(e) {
      if (!e || e.target.id === 'settings-modal') {
        // Save a change made just before closing right away, instead of
        // waiting for the auto-save delay.
        if (titanAutoSaveTimer) {
          clearTimeout(titanAutoSaveTimer);
          titanAutoSaveNow();
        }
        closeCreditsModal();
        /* closed */
      const modal = document.getElementById('settings-modal');
        if (modal) modal.style.display = 'none';
        if (typeof window.setCar3DFrozen === 'function') {
          window.setCar3DFrozen(false);
          idleRenderCountdown = 60;
          requestRender();
        }
      }
    }

    /* Pull-down to close Settings: swipe down starting on the header or any
       empty (non-interactive) area of the settings box, at the top of its
       scroll. Interactive elements and scrolled content are unaffected. */
    (function initSettingsSwipeDown() {
      try {
        const box = document.getElementById('modal-box-inner');
        if (!box) return;
        let startX = 0, startY = 0, tracking = false;
        function isEmptyStart(target) {
          if (!target || !target.closest) return false;
          // Interactive if the target or any ancestor up to (but excluding)
          // the settings box is a control or carries its own click handler.
          // The box itself has onclick="event.stopPropagation()" and must
          // not disqualify every start point inside it.
          let el = target;
          while (el && el !== box) {
            if (el.matches && el.matches('button, input, select, textarea, a, label, .switch')) return false;
            if (el.hasAttribute && el.hasAttribute('onclick')) return false;
            el = el.parentElement;
          }
          if (target.closest('.modal-header')) return true;
          if (target === box) return true;
          const cls = target.className ? String(target.className) : '';
          if (cls.indexOf('win11-settings-body') !== -1 || cls.indexOf('win11-settings-rail') !== -1 || /^tab-pane-/.test(target.id || '')) {
            let el = target;
            while (el && el !== box) {
              if (el.scrollHeight > el.clientHeight + 4 && el.scrollTop > 2) return false;
              el = el.parentElement;
            }
            return true;
          }
          return false;
        }
        box.addEventListener('pointerdown', function (ev) {
          tracking = false;
          if (ev.pointerType === 'mouse' && ev.button !== 0) return;
          if (!isEmptyStart(ev.target)) return;
          startX = ev.clientX; startY = ev.clientY; tracking = true;
        });
        box.addEventListener('pointerup', function (ev) {
          if (!tracking) return;
          tracking = false;
          const dy = ev.clientY - startY;
          const dx = ev.clientX - startX;
          if (dy > 70 && Math.abs(dy) > Math.abs(dx)) closeSettings();
        });
        box.addEventListener('pointercancel', function () { tracking = false; });
      } catch (e) {}
    })();

    function switchSettingsTab(tabKey) {
      const tabs = ['vehicle', 'appearance', 'alerts', 'sc360', 'doorlock', 'system', 'support'];
      tabs.forEach(t => {
        const btn = document.getElementById('tab-btn-' + t);
        const pane = document.getElementById('tab-pane-' + t);
        if (btn) btn.classList.toggle('active', t === tabKey);
        if (pane) pane.classList.toggle('active', t === tabKey);
      });
      idleRenderCountdown = 90;
      requestRender();
    }
    window.switchSettingsTab = switchSettingsTab;

    /* ========================================================
       SMART 360 + DOOR LOCK SETTINGS TABS
       Each option is an independent row with its own ON/OFF switch.
       ======================================================== */
    const SC360_MIN_SPEED = 1;
    const SC360_MAX_SPEED = 40;

    function clampSc360Speed(v) {
      const n = Math.round(Number(v));
      if (!isFinite(n)) return SC360_MIN_SPEED;
      return Math.max(SC360_MIN_SPEED, Math.min(SC360_MAX_SPEED, n));
    }

    function collectSc360Settings() {
      const openChk = document.getElementById('chk-sc360-open-below');
      const closeChk = document.getElementById('chk-sc360-close-above');
      const mediaChk = document.getElementById('chk-sc360-media');
      const steerChk = document.getElementById('chk-sc360-steer');
      const openInput = document.getElementById('sc360-open-below');
      const closeInput = document.getElementById('sc360-close-above');
      return {
        openEnabled: !!(openChk && openChk.checked),
        openSpeed: clampSc360Speed(openInput ? openInput.value : 5),
        closeEnabled: !!(closeChk && closeChk.checked),
        closeSpeed: clampSc360Speed(closeInput ? closeInput.value : 15),
        keepMusic: !!(mediaChk && mediaChk.checked),
        steeringCamera: !!(steerChk && steerChk.checked)
      };
    }

    function applySc360Settings(s) {
      if (!s) return;
      const openChk = document.getElementById('chk-sc360-open-below');
      const closeChk = document.getElementById('chk-sc360-close-above');
      const mediaChk = document.getElementById('chk-sc360-media');
      const steerChk = document.getElementById('chk-sc360-steer');
      const openInput = document.getElementById('sc360-open-below');
      const closeInput = document.getElementById('sc360-close-above');
      if (openChk && s.openEnabled !== undefined) openChk.checked = !!s.openEnabled;
      if (closeChk && s.closeEnabled !== undefined) closeChk.checked = !!s.closeEnabled;
      if (mediaChk && s.keepMusic !== undefined) mediaChk.checked = !!s.keepMusic;
      if (steerChk && s.steeringCamera !== undefined) steerChk.checked = !!s.steeringCamera;
      if (openInput && s.openSpeed !== undefined) openInput.value = String(clampSc360Speed(s.openSpeed));
      if (closeInput && s.closeSpeed !== undefined) closeInput.value = String(clampSc360Speed(s.closeSpeed));
      syncSc360ThresholdRows();
    }

    function pushSmart360Settings(silent) {
      const s = collectSc360Settings();
      if (window.AndroidBridge && typeof window.AndroidBridge.setSmart360Settings === 'function') {
        try { window.AndroidBridge.setSmart360Settings(JSON.stringify(s)); } catch (e) {}
      }
      if (!silent && typeof titanScheduleAutoSave === 'function') titanScheduleAutoSave();
    }

    function syncSc360ThresholdRows() {
      const below = document.getElementById('chk-sc360-open-below');
      const above = document.getElementById('chk-sc360-close-above');
      const belowRow = document.getElementById('sc360-open-below-row');
      const aboveRow = document.getElementById('sc360-close-above-row');
      if (belowRow) belowRow.classList.toggle('is-on', !!(below && below.checked));
      if (aboveRow) aboveRow.classList.toggle('is-on', !!(above && above.checked));
    }
    function onSc360OpenBelowChanged(checked) {
      const row = document.getElementById('sc360-open-below-row');
      if (row) row.classList.toggle('is-on', !!checked);
      pushSmart360Settings();
    }
    function onSc360CloseAboveChanged(checked) {
      const row = document.getElementById('sc360-close-above-row');
      if (row) row.classList.toggle('is-on', !!checked);
      pushSmart360Settings();
    }
    function stepSc360Threshold(inputId, direction) {
      const input = document.getElementById(inputId);
      if (!input) return;
      const step = 1; /* km/h — one by one */
      const min = Number(input.min) || SC360_MIN_SPEED;
      const max = Number(input.max) || SC360_MAX_SPEED;
      const current = Math.round(Number(input.value) || 0);
      const next = Math.max(min, Math.min(max, current + (direction < 0 ? -step : step)));
      input.value = String(next);
      if (inputId === 'sc360-open-below') updateSc360OpenBelow(next);
      else if (inputId === 'sc360-close-above') updateSc360CloseAbove(next);
    }
    function onSc360MediaChanged(checked) { pushSmart360Settings(); }
    function onSc360SteerChanged(checked) { pushSmart360Settings(); }
    function updateSc360OpenBelow(v) {
      const input = document.getElementById('sc360-open-below');
      const next = clampSc360Speed(v);
      if (input) input.value = String(next);
      pushSmart360Settings();
    }
    function updateSc360CloseAbove(v) {
      const input = document.getElementById('sc360-close-above');
      const next = clampSc360Speed(v);
      if (input) input.value = String(next);
      pushSmart360Settings();
    }
    function onDlOptionChanged(idx, checked) {
      if (idx === 1) {
        updateLockPillUi('speed_lock', !!checked);
        toggleVehicleConfig('speed_lock', !!checked);
      } else if (idx === 2) {
        updateLockPillUi('walk_lock', !!checked);
        toggleVehicleConfig('walk_lock', !!checked);
      } else if (idx === 3) {
        updateLockPillUi('off_unlock', !!checked);
        toggleVehicleConfig('off_unlock', !!checked);
      }
    }
    /* Mirror the three real lock-option states reported by the car.
       Smart Lock switches mirror the original Comfort Controls readback:
       raw vendor VehicleState IDs, ON=2 / OFF=1. Negative means "not
       reported yet", so we keep the last known UI state instead of forcing off. */
    function syncDoorLockSwitches(locks) {
      if (!locks) return;
      const items = [
        { id: 'chk-dl-1', raw: locks.speedLock, isOn: v => v === 2 },
        { id: 'chk-dl-2', raw: locks.walkLock, isOn: v => v === 2 },
        { id: 'chk-dl-3', raw: locks.offUnlock, isOn: v => v === 2 }
      ];
      items.forEach(item => {
        const el = document.getElementById(item.id);
        if (!el) return;
        if (item.raw === undefined || item.raw === null || Number(item.raw) < 0) return;
        const on = item.isOn(Number(item.raw));
        if (el.checked !== on) el.checked = on;
      });
    }

    /* ========================================================
       WINDOWS 11 FLUENT THEME (LIGHT / DARK / AUTO HEADLIGHTS) + ACCENT
       ======================================================== */
    const TITAN_PALETTE = [
      { id: 'electric_blue', hex: '#38BDF8', title: 'Sky Blue', titleKey: 'color-sky-blue' },
      { id: 'mango',         hex: '#F5B700', title: 'Golden Yellow', titleKey: 'color-golden-yellow' },
      { id: 'teal',          hex: '#00D4FF', title: 'Cyan Blue', titleKey: 'color-cyan-blue' },
      { id: 'forest_green',  hex: '#8ED8A8', title: 'Sage Pistachio', titleKey: 'color-sage-pistachio' },
      { id: 'sport_orange',  hex: '#FF6B1A', title: 'Vibrant Orange', titleKey: 'color-vibrant-orange' },
      { id: 'crimson',       hex: '#F29CB0', title: 'Blush Rose', titleKey: 'color-blush-rose' },
      { id: 'deep_indigo',   hex: '#B7A6F6', title: 'Soft Lavender', titleKey: 'color-soft-lavender' },
      { id: 'steel_grey',    hex: '#A6B8CC', title: 'Mist Slate', titleKey: 'color-mist-slate' },
      { id: 'obsidian',      hex: '#D9C5A7', title: 'Warm Sand', titleKey: 'color-warm-sand' },
      { id: 'snow_white',    hex: '#E8EDF3', title: 'Pearl Silk', titleKey: 'color-pearl-silk' }
    ];
    function _hexToRgb(hex) {
      const h = String(hex || '#000000').replace('#', '');
      return [parseInt(h.slice(0, 2), 16) || 0, parseInt(h.slice(2, 4), 16) || 0, parseInt(h.slice(4, 6), 16) || 0];
    }
    function _mixHex(h1, h2, t) {
      const a = _hexToRgb(h1), b = _hexToRgb(h2);
      const r = Math.round(a[0] + (b[0] - a[0]) * t);
      const g = Math.round(a[1] + (b[1] - a[1]) * t);
      const bl = Math.round(a[2] + (b[2] - a[2]) * t);
      return '#' + [r, g, bl].map(function (v) { return ('0' + Math.max(0, Math.min(255, v)).toString(16)).slice(-2); }).join('');
    }
    const WIN11_ACCENTS = {};
    const BG_TINTS = {};
    TITAN_PALETTE.forEach(function (c) {
      const rgb = _hexToRgb(c.hex);
      const lightAcc = (c.id === 'snow_white') ? '#475569' : _mixHex(c.hex, '#1E293B', 0.28);
      WIN11_ACCENTS[c.id] = { light: lightAcc, dark: c.hex, title: c.title };
      const darkStops = (c.id === 'snow_white')
        ? ['#1E242D', '#2D3644', '#434F61']
        : [_mixHex('#000000', c.hex, 0.14), _mixHex('#000000', c.hex, 0.28), _mixHex('#000000', c.hex, 0.44)];
      const lightStops = (c.id === 'snow_white')
        ? ['#FFFFFF', '#F6F8FB', '#E8EDF3']
        : [_mixHex('#FFFFFF', c.hex, 0.12), _mixHex('#FFFFFF', c.hex, 0.26), _mixHex('#FFFFFF', c.hex, 0.42)];
      BG_TINTS[c.id] = { swatch: c.hex, dark: darkStops, light: lightStops, glow: rgb };
    });
    function normalizePaletteKey(key, fallback) {
      const aliases = {
        petrol: 'teal', cyan: 'teal', winblue: 'electric_blue', ocean: 'electric_blue', blue: 'electric_blue',
        emerald: 'forest_green', green: 'forest_green', amber: 'mango', yellow: 'mango',
        copper: 'sport_orange', orange: 'sport_orange', rose: 'crimson', red: 'crimson', pink: 'crimson',
        violet: 'deep_indigo', indigo: 'deep_indigo', silver: 'steel_grey',
        black: 'obsidian', white: 'snow_white'
      };
      const k = String(key || '').trim();
      if (BG_TINTS[k]) return k;
      if (aliases[k] && BG_TINTS[aliases[k]]) return aliases[k];
      return fallback;
    }

    var uiThemeMode = 'dark';
    var uiAccentId = 'electric_blue';
    var autoHeadlightsOn = false;

    function hexToRgbaSoft(hex) {
      try {
        const n = parseInt(hex.slice(1), 16);
        return 'rgba(' + ((n >> 16) & 255) + ',' + ((n >> 8) & 255) + ',' + (n & 255) + ',0.16)';
      } catch (e) { return 'rgba(76,194,255,0.16)'; }
    }

    function renderAccentSwatches() {
      const row = document.getElementById('accent-swatches-row');
      if (!row) return;
      const lang = (typeof state !== 'undefined' && state.lang) ? state.lang : 'en';
      const dict = (typeof I18N !== 'undefined' && (I18N[lang] || I18N['en'])) || {};
      if (!row.hasChildNodes()) {
        TITAN_PALETTE.forEach(function (c) {
          const btn = document.createElement('button');
          btn.type = 'button';
          btn.className = 'accent-swatch';
          btn.setAttribute('data-accent', c.id);
          btn.title = c.title;
          btn.style.background = c.hex;
          btn.onclick = function () { setUiAccent(c.id); };
          row.appendChild(btn);
        });
      }
      row.querySelectorAll('.accent-swatch').forEach(function (sw) {
        const c = TITAN_PALETTE.find(function (p) { return p.id === sw.getAttribute('data-accent'); });
        if (c) sw.title = dict[c.titleKey] || c.title;
        sw.classList.toggle('active', sw.getAttribute('data-accent') === uiAccentId);
      });
    }

    function applyUiTheme(skipNative) {
      const isDark = (uiThemeMode === 'dark') || (uiThemeMode === 'auto' && autoHeadlightsOn);
      document.documentElement.classList.toggle('win11-light', !isDark);
      document.documentElement.classList.toggle('win11-dark', isDark);

      uiAccentId = normalizePaletteKey(uiAccentId, 'electric_blue');
      const pal = WIN11_ACCENTS[uiAccentId] || WIN11_ACCENTS.electric_blue;
      const hex = isDark ? pal.dark : pal.light;
      const accLum = hexLuminance(hex);
      document.documentElement.style.setProperty('--w-accent', hex);
      document.documentElement.style.setProperty('--w-accent-soft', hexToRgbaSoft(hex));
      document.documentElement.style.setProperty('--w-accent-text', accLum >= 0.55 ? '#0A0A0A' : '#FFFFFF');

      ['light', 'dark', 'auto'].forEach(function (m) {
        const b = document.getElementById('theme-mode-' + m);
        if (b) b.classList.toggle('active', uiThemeMode === m);
      });
      renderAccentSwatches();

      state.uiThemeMode = uiThemeMode;
      state.uiAccent = uiAccentId;
      try {
        localStorage.setItem('shine_ui_theme_mode', uiThemeMode);
        localStorage.setItem('shine_ui_accent', uiAccentId);
      } catch (e) {}

      if (!skipNative && window.AndroidBridge && typeof window.AndroidBridge.setUiTheme === 'function') {
        try { window.AndroidBridge.setUiTheme(uiThemeMode, uiAccentId, state.lang || 'en'); } catch (e) {}
      }
    }

    function setUiThemeMode(mode) {
      uiThemeMode = (mode === 'light' || mode === 'auto') ? mode : 'dark';
      applyUiTheme(false);
    }
    window.setUiThemeMode = setUiThemeMode;

    function setUiAccent(accentId) {
      uiAccentId = normalizePaletteKey(accentId, 'electric_blue');
      applyUiTheme(false);
    }
    window.setUiAccent = setUiAccent;

    window.onAutoHeadlightTheme = function (headlightsOn) {
      autoHeadlightsOn = !!headlightsOn;
      if (uiThemeMode === 'auto') applyUiTheme(true);
      if (bg3dMode === 'auto' || wpBgMode === 'auto') applyBackdropTheme(true);
    };

    window.syncUiThemeToNative = function () {
      applyUiTheme(false);
      applyBackdropTheme(false);
    };

    /* ========================================================
       3D & WIDGET PAGES BACKDROP THEME + WALLPAPER PICKER
       ======================================================== */
    var bg3dMode = 'dark';
    var bg3dTint = 'teal';
    var wpBgMode = 'same';
    var wpBgTint = 'teal';
    var wpWallName = '';
    try {
      bg3dMode = localStorage.getItem('shine_bg3d_mode') || 'dark';
      bg3dTint = normalizePaletteKey(localStorage.getItem('shine_bg3d_tint'), 'teal');
      wpBgMode = localStorage.getItem('shine_wpbg_mode') || 'same';
      wpBgTint = normalizePaletteKey(localStorage.getItem('shine_wpbg_tint'), 'teal');
      wpWallName = localStorage.getItem('shine_wpbg_name') || '';
    } catch (e) {}

    function renderBgTintRow(rowId, activeKey, handlerName) {
      const wrap = document.getElementById(rowId);
      if (!wrap) return;
      if (!wrap.hasChildNodes()) {
        TITAN_PALETTE.forEach(function (c) {
          const btn = document.createElement('button');
          btn.type = 'button';
          btn.className = 'bg-tint-dot';
          btn.setAttribute('data-tint', c.id);
          btn.title = c.title;
          btn.style.background = c.hex;
          btn.onclick = function () {
            if (typeof window[handlerName] === 'function') window[handlerName](c.id);
          };
          wrap.appendChild(btn);
        });
      }
      wrap.querySelectorAll('.bg-tint-dot').forEach(function (btn) {
        btn.classList.toggle('active', btn.getAttribute('data-tint') === activeKey);
      });
    }

    function updateWpImageStatusUi(hasWall) {
      const el = document.getElementById('wpbg-image-status');
      if (!el) return;
      const ar = (state.lang === 'ar');
      const ru = (state.lang === 'ru');
      if (hasWall) {
        el.textContent = wpWallName
          ? ((ar ? 'الصورة: ' : (ru ? 'Фото: ' : 'Wallpaper: ')) + wpWallName)
          : (ar ? 'تم ضبط خلفية مخصصة بنجاح' : (ru ? 'Фон установлен' : 'Custom wallpaper active'));
      } else {
        el.textContent = ar ? 'لم يتم اختيار صورة بعد' : (ru ? 'Фото не выбрано' : 'No image selected');
      }
    }

    function hexLuminance(hex) {
      const h = String(hex || '').replace('#', '').trim();
      if (h.length !== 6) return 0;
      const r = parseInt(h.slice(0, 2), 16);
      const g = parseInt(h.slice(2, 4), 16);
      const b = parseInt(h.slice(4, 6), 16);
      return (0.299 * r + 0.587 * g + 0.114 * b) / 255;
    }

    function applyBackdropTheme(skipNative) {
      bg3dTint = normalizePaletteKey(bg3dTint, 'teal');
      wpBgTint = normalizePaletteKey(wpBgTint, 'teal');
      const pal = BG_TINTS[bg3dTint] || BG_TINTS.teal;
      const is3dDark = (bg3dMode === 'dark') || (bg3dMode === 'auto' && autoHeadlightsOn);
      const darkCols = pal.dark;
      const lightCols = pal.light;
      const base = is3dDark ? '#000000' : '#F5F7FA';
      const glow = pal.glow;
      const topBgColor = darkCols[1];
      const isTopLight = hexLuminance(topBgColor) >= 0.55;

      document.documentElement.classList.toggle('bg-3d-light', !is3dDark);
      document.documentElement.classList.toggle('top-hud-light-bg', isTopLight);
      document.documentElement.classList.toggle('top-hud-dark-bg', !isTopLight);

      const amb = document.querySelector('.bg-ambient-layer');
      if (amb) {
        amb.style.background = is3dDark
          ? ('linear-gradient(180deg, ' + darkCols[1] + ' 0%, ' + darkCols[2] + ' 38%, ' + darkCols[1] + ' 68%, ' + darkCols[0] + ' 84%, #000000 97%, #000000 100%)')
          : ('linear-gradient(180deg, ' + darkCols[1] + ' 0%, ' + darkCols[2] + ' 38%, ' + darkCols[1] + ' 58%, ' + lightCols[2] + ' 76%, ' + lightCols[0] + ' 89%, #F5F7FA 97%, #F5F7FA 100%)');
      }

      const glowEl = document.querySelector('.petroleum-ambient-glow');
      if (glowEl) {
        glowEl.style.background = 'radial-gradient(ellipse 68% 48% at 50% 52%, '
          + 'rgba(' + glow[0] + ',' + glow[1] + ',' + glow[2] + ',0.42) 0%, '
          + 'rgba(' + glow[0] + ',' + glow[1] + ',' + glow[2] + ',0.56) 28%, '
          + 'rgba(' + glow[0] + ',' + glow[1] + ',' + glow[2] + ',0.34) 56%, '
          + 'rgba(' + glow[0] + ',' + glow[1] + ',' + glow[2] + ',0.12) 82%, '
          + 'transparent 100%)';
      }

      const fadeEl = document.querySelector('.bottom-seamless-gradient');
      if (fadeEl) {
        if (is3dDark) {
          fadeEl.style.background = 'linear-gradient(180deg, rgba(0,0,0,0) 0%, rgba(0,0,0,0.12) 20%, rgba(0,0,0,0.35) 38%, rgba(0,0,0,0.72) 52%, rgba(0,0,0,0.94) 62%, #000000 72%, #000000 100%)';
        } else {
          fadeEl.style.background = 'linear-gradient(180deg, rgba(245,247,250,0) 0%, rgba(245,247,250,0.18) 20%, rgba(245,247,250,0.44) 38%, rgba(245,247,250,0.78) 52%, rgba(245,247,250,0.95) 62%, #F5F7FA 72%, #F5F7FA 100%)';
        }
      }

      ['light', 'dark', 'auto'].forEach(function (m) {
        const b = document.getElementById('bg3d-mode-' + m);
        if (b) b.classList.toggle('active', bg3dMode === m);
      });
      ['same', 'light', 'dark', 'auto', 'image'].forEach(function (m) {
        const b = document.getElementById('wpbg-mode-' + m);
        if (b) b.classList.toggle('active', wpBgMode === m);
      });

      renderBgTintRow('bg3d-tints-row', bg3dTint, 'setBg3dTint');
      const wpTintsRow = document.getElementById('wpbg-tints-row');
      if (wpTintsRow) {
        wpTintsRow.style.display = (wpBgMode !== 'same' && wpBgMode !== 'image') ? 'flex' : 'none';
        renderBgTintRow('wpbg-tints-row', wpBgTint, 'setWpBgTint');
      }
      const wpImgRow = document.getElementById('wpbg-image-row');
      if (wpImgRow) {
        wpImgRow.style.display = (wpBgMode === 'image') ? 'flex' : 'none';
      }
      let hasWall = false;
      if (window.AndroidBridge && typeof window.AndroidBridge.hasWidgetWallpaper === 'function') {
        try { hasWall = !!window.AndroidBridge.hasWidgetWallpaper(); } catch (e) {}
      }
      updateWpImageStatusUi(hasWall);

      state.bg3dMode = bg3dMode;
      state.bg3dTint = bg3dTint;
      state.wpBgMode = wpBgMode;
      state.wpBgTint = wpBgTint;
      try {
        localStorage.setItem('shine_bg3d_mode', bg3dMode);
        localStorage.setItem('shine_bg3d_tint', bg3dTint);
        localStorage.setItem('shine_wpbg_mode', wpBgMode);
        localStorage.setItem('shine_wpbg_tint', wpBgTint);
      } catch (e) {}

      if (!skipNative && window.AndroidBridge && typeof window.AndroidBridge.setBackdropConfig === 'function') {
        try { window.AndroidBridge.setBackdropConfig(bg3dMode, bg3dTint, wpBgMode, wpBgTint); } catch (e) {}
      }
      /* noop */
      if (typeof titanUpdateExpanderSummaries === 'function') titanUpdateExpanderSummaries();
    }

    function setBg3dMode(mode) {
      bg3dMode = (mode === 'light' || mode === 'auto') ? mode : 'dark';
      applyBackdropTheme(false);
    }
    window.setBg3dMode = setBg3dMode;

    function setBg3dTint(tint) {
      bg3dTint = normalizePaletteKey(tint, 'teal');
      applyBackdropTheme(false);
    }
    window.setBg3dTint = setBg3dTint;

    function setWpBgMode(mode) {
      wpBgMode = (mode === 'light' || mode === 'dark' || mode === 'auto' || mode === 'image') ? mode : 'same';
      applyBackdropTheme(false);
      if (wpBgMode === 'image' && window.AndroidBridge
          && typeof window.AndroidBridge.hasWidgetWallpaper === 'function'
          && !window.AndroidBridge.hasWidgetWallpaper()) {
        pickWidgetWallpaperFromSettings();
      }
    }
    window.setWpBgMode = setWpBgMode;

    function setWpBgTint(tint) {
      wpBgTint = normalizePaletteKey(tint, 'teal');
      applyBackdropTheme(false);
    }
    window.setWpBgTint = setWpBgTint;

    function pickWidgetWallpaperFromSettings() {
      if (window.AndroidBridge && typeof window.AndroidBridge.pickWidgetWallpaper === 'function') {
        try { window.AndroidBridge.pickWidgetWallpaper(); } catch (e) {}
      }
    }
    window.pickWidgetWallpaperFromSettings = pickWidgetWallpaperFromSettings;

    function clearWidgetWallpaperFromSettings() {
      wpWallName = '';
      try { localStorage.removeItem('shine_wpbg_name'); } catch (e) {}
      wpBgMode = 'same';
      if (window.AndroidBridge && typeof window.AndroidBridge.clearWidgetWallpaper === 'function') {
        try { window.AndroidBridge.clearWidgetWallpaper(); } catch (e) {}
      }
      applyBackdropTheme(false);
    }
    window.clearWidgetWallpaperFromSettings = clearWidgetWallpaperFromSettings;

    window.onWidgetWallpaperUpdated = function (ok, name) {
      if (ok) {
        wpBgMode = 'image';
        wpWallName = name || '';
        try { localStorage.setItem('shine_wpbg_name', wpWallName); } catch (e) {}
      }
      applyBackdropTheme(true);
    };

    /* ========================================================
       WIDGET PAGES SYNC (DEFAULT PAGE + OPTIONAL LOCK LAYOUT)
       ======================================================== */
    function refreshWidgetPagesUi() {
      let info = { count: 1, homeIndex: 0, layoutLocked: !!state.widgetLayoutLocked };
      if (window.AndroidBridge && typeof window.AndroidBridge.getWidgetPagesStateJson === 'function') {
        try { info = JSON.parse(window.AndroidBridge.getWidgetPagesStateJson() || '{}'); } catch (e) {}
      }
      const count = Math.max(1, Math.min(3, Number(info.count) || 1));
      const homeIdx = Math.max(0, Math.min(count - 1, Number(info.homeIndex) || 0));
      for (let i = 0; i < 3; i++) {
        const b = document.getElementById('wp-def-' + i);
        if (b) {
          b.style.display = (i < count) ? '' : 'none';
          b.classList.toggle('active', i === homeIdx);
        }
      }
      const chkLock = document.getElementById('chk-widget-lock');
      if (chkLock) chkLock.checked = !!info.layoutLocked;
      state.widgetLayoutLocked = !!info.layoutLocked;
    }
    window.refreshWidgetPagesUi = refreshWidgetPagesUi;

    function setWidgetDefaultPageOption(idx) {
      if (window.AndroidBridge && typeof window.AndroidBridge.setWidgetDefaultPage === 'function') {
        try { window.AndroidBridge.setWidgetDefaultPage(idx); } catch (e) {}
      }
      refreshWidgetPagesUi();
    }
    window.setWidgetDefaultPageOption = setWidgetDefaultPageOption;

    function onWidgetLockChanged(locked) {
      state.widgetLayoutLocked = !!locked;
      if (window.AndroidBridge && typeof window.AndroidBridge.setWidgetLayoutLocked === 'function') {
        try { window.AndroidBridge.setWidgetLayoutLocked(!!locked); } catch (e) {}
      }
    }
    window.onWidgetLockChanged = onWidgetLockChanged;

    // Auto-block CockpitPager horizontal swipes whenever ANY modal, drawer,
    // ShineWave Studio, or range seekbar is active.
    // Also freeze 3D WebGL model & touch behind ALL modals/overlays EXCEPT Sunroof & Audio Source dropdown.
    var _lastPagerBlocked = false;
    var _lastModal3DPaused = false;
    var _seekbarTouching = false;
    var _seekbarSafetyTimer = 0;
    function syncPagerModalBlocking() {
      let blocked = _seekbarTouching;
      let freeze3d = false;
      const overlays = document.querySelectorAll('.modal-overlay, .sunroof-bar-overlay, .connectivity-modal-overlay, .swqp-overlay, #sw-studio-overlay');
      for (let i = 0; i < overlays.length; i++) {
        const el = overlays[i];
        const cs = window.getComputedStyle(el);
        const visible = cs && cs.display !== 'none' && cs.visibility !== 'hidden'
          && (el.offsetWidth > 0 || el.offsetHeight > 0);
        if (visible && (el.classList.contains('active') || cs.display !== 'none')) {
          blocked = true;
          if (!el.classList.contains('sunroof-bar-overlay') && el.id !== 'sunroof-modal') {
            freeze3d = true;
          }
        }
      }
      if (freeze3d !== _lastModal3DPaused) {
        _lastModal3DPaused = freeze3d;
        if (typeof window.setModal3DPaused === 'function') {
          try { window.setModal3DPaused(freeze3d); } catch (e) {}
        }
      }
      if (blocked !== _lastPagerBlocked) {
        _lastPagerBlocked = blocked;
        if (window.AndroidBridge && typeof window.AndroidBridge.setPagerModalBlocking === 'function') {
          try { window.AndroidBridge.setPagerModalBlocking(blocked); } catch (e) {}
        }
      }
    }
    try {
      let _pagerObsRaf = 0;
      const _overlaySelector = '.modal-overlay, .sunroof-bar-overlay, .connectivity-modal-overlay, .swqp-overlay, #sw-studio-overlay';
      const _pagerObs = new MutationObserver(function (records) {
        if (records) {
          for (let ri = 0; ri < records.length; ri++) {
            if (records[ri].type === 'childList') {
              observeModalOverlays();
              break;
            }
          }
        }
        if (_pagerObsRaf) return;
        _pagerObsRaf = requestAnimationFrame(function () {
          _pagerObsRaf = 0;
          syncPagerModalBlocking();
        });
      });
      function observeModalOverlays() {
        _pagerObs.disconnect();
        _pagerObs.observe(document.body, { attributes: true, attributeFilter: ['class'], childList: true });
        const els = document.querySelectorAll(_overlaySelector);
        for (let i = 0; i < els.length; i++) {
          _pagerObs.observe(els[i], { attributes: true, attributeFilter: ['style', 'class'] });
        }
      }
      observeModalOverlays();
      const _endSeekTouch = function () {
        if (_seekbarSafetyTimer) {
          clearTimeout(_seekbarSafetyTimer);
          _seekbarSafetyTimer = 0;
        }
        if (_seekbarTouching) {
          _seekbarTouching = false;
          syncPagerModalBlocking();
        }
      };
      document.addEventListener('touchstart', function (e) {
        if (e.target && e.target.closest && e.target.closest('input[type="range"], .sw-progress-wrap, #sw-progress-bar')) {
          _seekbarTouching = true;
          if (_seekbarSafetyTimer) clearTimeout(_seekbarSafetyTimer);
          _seekbarSafetyTimer = setTimeout(_endSeekTouch, 3500);
          syncPagerModalBlocking();
        }
      }, { passive: true });
      document.addEventListener('touchend', _endSeekTouch, { passive: true });
      document.addEventListener('touchcancel', _endSeekTouch, { passive: true });
      document.addEventListener('pointerup', _endSeekTouch, { passive: true });
      document.addEventListener('pointercancel', _endSeekTouch, { passive: true });
      window.addEventListener('blur', _endSeekTouch);
    } catch (e) {}

    // Restore persisted theme immediately on load
    try {
      const savedMode = localStorage.getItem('shine_ui_theme_mode');
      const savedAcc = localStorage.getItem('shine_ui_accent');
      if (savedMode) uiThemeMode = savedMode;
      if (savedAcc) uiAccentId = normalizePaletteKey(savedAcc, 'electric_blue');
      applyUiTheme(false);
    } catch (e) {}

    function setCarColor(hex, el) {
      if (hex === '#ffffff') hex = '#e2e8f0';
      state.carColor = hex;
      document.querySelectorAll('.color-dot').forEach(d => {
        d.classList.remove('active');
        const bg = (d.getAttribute('style') || '').toLowerCase();
        const oc = (d.getAttribute('onclick') || '').toLowerCase();
        if (bg.includes(hex.toLowerCase()) || oc.includes(hex.toLowerCase())) {
          d.classList.add('active');
        }
      });
      if (el) el.classList.add('active');
      if (typeof updateCarPaint === 'function') updateCarPaint();
    }
    window.setCarColor = setCarColor;
    window.openSettings = openSettings;
    window.closeSettings = closeSettings;

    function openCreditsModal(e) {
      if (e && e.stopPropagation) e.stopPropagation();
      const modal = document.getElementById('credits-modal');
      if (modal) modal.style.display = 'flex';
    }
    function closeCreditsModal(e) {
      if (!e || e.target.id === 'credits-modal') {
        const modal = document.getElementById('credits-modal');
        if (modal) modal.style.display = 'none';
      }
    }
    function triggerManualUpdateCheck() {
      const isAr = state.lang === 'ar';
      const isRu = state.lang === 'ru';
      const msg = isAr ? 'جاري فحص التحديثات من GitHub...' : (isRu ? 'Проверка обновлений GitHub...' : 'Checking GitHub for updates...');
      showLauncherToast(msg, 2500);
      if (window.AndroidBridge && typeof window.AndroidBridge.checkForUpdates === 'function') {
        window.AndroidBridge.checkForUpdates(false);
      } else {
        // Desktop preview only (no car connected, so no real update check happens).
        // No version number here on purpose: the real number lives only in AndroidManifest.xml.
        setTimeout(() => {
          showLauncherToast(isAr ? '✓ أنت تستخدم أحدث إصدار (معاينة)' : (isRu ? '✓ У вас актуальная версия (предпросмотр)' : '✓ You are on the latest version (preview)'), 2500);
        }, 1200);
      }
    }
    window.triggerManualUpdateCheck = triggerManualUpdateCheck;

    window.openCreditsModal = openCreditsModal;
    window.closeCreditsModal = closeCreditsModal;

    function setDefaultPageOption(page) {
      const normalized = (page === 'widgets') ? 'widgets' : 'main';
      state.defaultPage = normalized;
      try { localStorage.setItem('shine_default_page', normalized); } catch (e) {}
    }
    window.setDefaultPageOption = setDefaultPageOption;

    /* ========================================================
       BACK UP AND RESTORE SETTINGS
       The backup holds only the launcher's own settings (no passwords, no Wi-Fi):
       the saved settings plus a fixed list of page-storage keys. Restoring checks
       the file, asks "Replace your current settings?", then reloads the screen.
       ======================================================== */
    var SETTINGS_BACKUP_KEYS = [
      'shine_cockpit_settings', 'shine_cockpit_lang', 'shine_cockpit_num_format',
      'shine_default_page', 'shine_quick_apps_slots_v3',
      'shine_wave_active_source', 'shine_weather', 'shine_fuel_price',
      'shine_ui_theme_mode', 'shine_ui_accent',
      'shine_bg3d_mode', 'shine_bg3d_tint',
      'shine_wpbg_mode', 'shine_wpbg_tint', 'shine_wpbg_name',
      'shine_sunroof_user_state', 'shine_ram_excluded_apps'
    ];
    var pendingRestore = null;

    function settingsDict() { return I18N[state.lang] || I18N['en']; }

    function buildSettingsBackup() {
      let userSettings = null;
      try {
        const raw = (window.AndroidBridge && window.AndroidBridge.getSettings) ? window.AndroidBridge.getSettings()
          : localStorage.getItem('shine_cockpit_settings');
        if (raw) userSettings = JSON.parse(raw);
      } catch (e) {}
      const store = {};
      SETTINGS_BACKUP_KEYS.forEach(function (k) {
        try { const v = localStorage.getItem(k); if (v !== null) store[k] = v; } catch (e) {}
      });
      let extraNativeData = null;
      if (window.AndroidBridge && typeof window.AndroidBridge.getExtraBackupDataJson === 'function') {
        try {
          const extraRaw = window.AndroidBridge.getExtraBackupDataJson();
          if (extraRaw) extraNativeData = JSON.parse(extraRaw);
        } catch (e) {}
      }
      return JSON.stringify({
        app: 'Titan Launcher', type: 'settings-backup', version: 3,
        created: new Date().toISOString(), userSettings: userSettings, localStorage: store,
        extraNativeData: extraNativeData
      }, null, 2);
    }

    function backupLauncherSettings() {
      const json = buildSettingsBackup();
      if (window.AndroidBridge && window.AndroidBridge.backupSettings) {
        try { window.AndroidBridge.backupSettings(json); } catch (e) {}
        return;
      }
      // Desktop browser preview: download the file instead.
      try {
        const a = document.createElement('a');
        a.href = URL.createObjectURL(new Blob([json], { type: 'application/json' }));
        a.download = 'titan-launcher-settings-' + new Date().toISOString().slice(0, 10) + '.json';
        document.body.appendChild(a); a.click(); a.remove();
        window.onSettingsBackupResult(true, '');
      } catch (e) { window.onSettingsBackupResult(false, ''); }
    }

    window.onSettingsBackupResult = function (ok, where) {
      const d = settingsDict();
      if (where === 'cancelled') return;
      let msg = ok ? (where ? (d['backup_ok_where'] || '\u2713 Settings saved to {w}').replace('{w}', where)
                            : (d['backup_ok'] || '\u2713 Settings saved'))
                   : (d['backup_fail'] || 'Could not save the settings');
      if (typeof showLauncherToast === 'function') showLauncherToast(msg, 3500);
    };

    function restoreLauncherSettings() {
      if (window.AndroidBridge && window.AndroidBridge.restoreSettings) {
        try { window.AndroidBridge.restoreSettings(); } catch (e) {}
        return;
      }
      // Desktop browser preview: pick a file.
      const input = document.createElement('input');
      input.type = 'file';
      input.accept = '.json,application/json';
      input.onchange = function () {
        const f = input.files && input.files[0];
        if (!f) return;
        const r = new FileReader();
        r.onload = function () { window.onSettingsRestoreFile(String(r.result || '')); };
        r.readAsText(f);
      };
      input.click();
    }

    // Checks the file; only known keys with plain text values are accepted.
    function parseSettingsBackup(text) {
      if (typeof text !== 'string' || !text || text.length > 8388608) return null;
      let obj;
      try { obj = JSON.parse(text); } catch (e) { return null; }
      if (!obj || obj.app !== 'Titan Launcher' || obj.type !== 'settings-backup' || typeof obj.version !== 'number') return null;
      const store = {};
      const src = (obj.localStorage && typeof obj.localStorage === 'object') ? obj.localStorage : {};
      SETTINGS_BACKUP_KEYS.forEach(function (k) {
        if (typeof src[k] === 'string' && src[k].length <= 65536) store[k] = src[k];
      });
      const us = (obj.userSettings && typeof obj.userSettings === 'object' && !Array.isArray(obj.userSettings)) ? obj.userSettings : null;
      const extra = (obj.extraNativeData && typeof obj.extraNativeData === 'object' && !Array.isArray(obj.extraNativeData)) ? obj.extraNativeData : null;
      if (!us && !Object.keys(store).length && !extra) return null;
      return { created: typeof obj.created === 'string' ? obj.created : '', userSettings: us, store: store, extraNativeData: extra };
    }

    function renderRestoreConfirm() {
      if (!pendingRestore) return;
      const d = settingsDict();
      const when = pendingRestore.created ? pendingRestore.created.slice(0, 10) : '?';
      const msg = document.getElementById('settings-restore-msg');
      if (msg) msg.innerText = (d['restore_confirm'] || 'Replace your current settings with this backup ({d})?').replace('{d}', window.toLangDigits(when));
    }
    window.renderRestoreConfirm = renderRestoreConfirm;

    window.onSettingsRestoreFile = function (text) {
      const d = settingsDict();
      if (text === null || text === undefined) {
        if (typeof showLauncherToast === 'function') showLauncherToast(d['restore_none'] || 'No settings backup found', 3500);
        return;
      }
      const parsed = parseSettingsBackup(text);
      if (!parsed) {
        if (typeof showLauncherToast === 'function') showLauncherToast(d['restore_bad'] || 'This file is not a Titan Launcher settings backup', 4000);
        return;
      }
      pendingRestore = parsed;
      renderRestoreConfirm();
      const modal = document.getElementById('settings-restore-modal');
      if (modal) modal.style.display = 'flex';
    };

    function closeRestoreConfirm(e) {
      if (e && e.target && e.target.id !== 'settings-restore-modal') return;
      pendingRestore = null;
      const modal = document.getElementById('settings-restore-modal');
      if (modal) modal.style.display = 'none';
    }

    function confirmRestoreSettings() {
      const p = pendingRestore;
      closeRestoreConfirm();
      if (!p) return;
      Object.keys(p.store).forEach(function (k) {
        try { localStorage.setItem(k, p.store[k]); } catch (e) {}
      });
      if (p.userSettings) {
        const json = JSON.stringify(p.userSettings);
        try { localStorage.setItem('shine_cockpit_settings', json); } catch (e) {}
        if (window.AndroidBridge && window.AndroidBridge.saveSettings) {
          try { window.AndroidBridge.saveSettings(json); } catch (e) {}
        }
      }
      if (p.extraNativeData && window.AndroidBridge && typeof window.AndroidBridge.restoreExtraBackupDataJson === 'function') {
        try { window.AndroidBridge.restoreExtraBackupDataJson(JSON.stringify(p.extraNativeData)); } catch (e) {}
      }
      const d = settingsDict();
      if (typeof showLauncherToast === 'function') showLauncherToast(d['restore_done'] || '\u2713 Settings restored', 2000);
      // Reload so every screen picks up the restored settings.
      setTimeout(function () { location.reload(); }, 1200);
    }

    function setDefaultLauncher() {
      var lang = state.lang === 'ar' || state.lang === 'ru' ? state.lang : 'en';
      if (window.AndroidBridge && typeof window.AndroidBridge.setDefaultLauncher === 'function') {
        window.AndroidBridge.setDefaultLauncher();
        var openingMsg;
        if (lang === 'ar') openingMsg = 'جارٍ فتح خيارات تعيين المشغل الافتراضي...';
        else if (lang === 'ru') openingMsg = 'Открываются параметры лаунчера по умолчанию...';
        else openingMsg = 'Opening Default Launcher settings...';
        showLauncherToast(openingMsg);
      } else {
        var simulatedMsg;
        if (lang === 'ar') simulatedMsg = 'تعيين المشغل الافتراضي متاح على الجهاز فقط';
        else if (lang === 'ru') simulatedMsg = 'Настройка лаунчера по умолчанию доступна только на устройстве';
        else simulatedMsg = 'Default launcher intent simulated (AndroidBridge required)';
        showLauncherToast(simulatedMsg);
      }
    }

    /* ========================================================
       WEATHER ON THE MAIN SCREEN (optional, off by default)
       The driver types a city once; Java asks Open-Meteo (free, no account)
       for today's forecast for that city. Shown next to the date as an icon,
       the temperature now, and today's high / low. Hidden when switched off,
       when there is no internet, or when the data is older than 3 hours.
       Saved in page storage: shine_weather (switch + city), shine_weather_cache.
       ======================================================== */
    var WEATHER_REFRESH_MS = 30 * 60 * 1000;
    var WEATHER_MAX_AGE_MS = 3 * 60 * 60 * 1000;
    var weatherCityResults = [];

    function weatherConfig() {
      try { const c = JSON.parse(localStorage.getItem('shine_weather') || '{}'); return (c && typeof c === 'object') ? c : {}; } catch (e) { return {}; }
    }
    function saveWeatherConfig(c) { try { localStorage.setItem('shine_weather', JSON.stringify(c)); } catch (e) {} }

    function weatherIcon(code, rainPct, isDay) {
      if (code >= 95) return '\u26C8';             // thunderstorm
      if (code >= 71 && code <= 77) return '\u2744'; // snow
      if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82) || rainPct >= 60) return '\uD83C\uDF27'; // rain
      if (code === 45 || code === 48) return '\uD83C\uDF2B'; // fog
      if (code >= 1 && code <= 3) return '\u26C5';   // partly cloudy
      if (isDay === 0) return '\uD83C\uDF19';       // clear night
      return '\u2600';                                // clear
    }

    function weatherConditionText(code, lang) {
      const l = (lang === 'ar' || lang === 'ru') ? lang : 'en';
      const map = {
        clear:  { ar: 'صافي', en: 'Clear Sky', ru: 'Ясно' },
        mainly: { ar: 'صافي غالباً', en: 'Mainly Clear', ru: 'Преимущ. ясно' },
        partly: { ar: 'غائم جزئياً', en: 'Partly Cloudy', ru: 'Переменная облачность' },
        clouds: { ar: 'غائم', en: 'Overcast', ru: 'Пасмурно' },
        fog:    { ar: 'ضباب', en: 'Foggy', ru: 'Туман' },
        drizzle:{ ar: 'رذاذ خفيف', en: 'Drizzle', ru: 'Морось' },
        rain:   { ar: 'ممطر', en: 'Rain', ru: 'Дождь' },
        snow:   { ar: 'ثلوج', en: 'Snow', ru: 'Снег' },
        shower: { ar: 'زخات مطر', en: 'Showers', ru: 'Ливень' },
        storm:  { ar: 'عاصفة رعدية', en: 'Thunderstorm', ru: 'Гроза' }
      };
      let k = 'clear';
      if (code >= 95) k = 'storm';
      else if (code >= 80 && code <= 82) k = 'shower';
      else if (code >= 71 && code <= 77) k = 'snow';
      else if (code >= 61 && code <= 67) k = 'rain';
      else if (code >= 51 && code <= 57) k = 'drizzle';
      else if (code === 45 || code === 48) k = 'fog';
      else if (code === 3) k = 'clouds';
      else if (code === 2) k = 'partly';
      else if (code === 1) k = 'mainly';
      return map[k][l];
    }

    function weatherShortDay(isoDate, idx, lang) {
      const l = (lang === 'ar' || lang === 'ru') ? lang : 'en';
      if (idx === 0) return l === 'ar' ? 'اليوم' : (l === 'ru' ? 'Сегодня' : 'Today');
      try {
        const parts = String(isoDate || '').split('-');
        if (parts.length === 3) {
          const dt = new Date(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2]));
          const loc = l === 'ar' ? 'ar-EG' : (l === 'ru' ? 'ru-RU' : 'en-US');
          return dt.toLocaleDateString(loc, { weekday: 'short' });
        }
      } catch (e) {}
      return isoDate || '';
    }

    function renderWeather() {
      const el = document.getElementById('sb-weather');
      if (!el) return;
      const cfg = weatherConfig();
      let cache = null;
      try { cache = JSON.parse(localStorage.getItem('shine_weather_cache') || 'null'); } catch (e) {}
      if (!cfg.enabled || !cfg.city || !cache || !cache.d) {
        el.style.display = 'none';
        return;
      }
      const d = cache.d;
      const L = window.toLangDigits;
      const now = Math.round(d.current.temperature_2m);
      const hi = Math.round(d.daily.temperature_2m_max[0]);
      const lo = Math.round(d.daily.temperature_2m_min[0]);
      const rain = d.daily.precipitation_probability_max ? (d.daily.precipitation_probability_max[0] || 0) : 0;
      const isOffline = (Date.now() - cache.t > WEATHER_MAX_AGE_MS) || (typeof navigator !== 'undefined' && navigator.onLine === false);
      el.classList.toggle('offline', isOffline);
      const iconStr = weatherIcon(d.current.weather_code, rain, d.current.is_day);
      el.textContent = iconStr + ' ' + L(now) + '\u00B0  ' + L(hi) + '\u00B0/' + L(lo) + '\u00B0';
      el.style.display = '';
      if (window.AndroidBridge && typeof window.AndroidBridge.updateWidgetWeatherSnapshot === 'function') {
        try {
          window.AndroidBridge.updateWidgetWeatherSnapshot(iconStr, L(now) + '\u00B0', L(hi) + '\u00B0/' + L(lo) + '\u00B0', L(Math.round(rain)) + '%');
        } catch (e) {}
      }
      const openModal = document.getElementById('weather-forecast-modal');
      if (openModal && openModal.style.display === 'flex') {
        openWeatherForecastModal();
      }
    }
    window.renderWeather = renderWeather;

    function renderWeatherModalMessage(message, icon) {
      const modal = document.getElementById('weather-forecast-modal');
      if (!modal) return;
      var lang = (state.lang === 'ar' || state.lang === 'ru') ? state.lang : 'en';
      const dict = I18N[lang] || I18N['en'] || {};
      const cfg = weatherConfig();
      const titleEl = document.getElementById('weather-modal-title');
      const descEl = document.getElementById('weather-modal-desc');
      const iconEl = document.getElementById('weather-modal-icon');
      const tempEl = document.getElementById('weather-modal-temp');
      const mHiLo = document.getElementById('weather-metric-hilo');
      const mHum = document.getElementById('weather-metric-hum');
      const mWind = document.getElementById('weather-metric-wind');
      const mRain = document.getElementById('weather-metric-rain');
      const hourlyList = document.getElementById('weather-hourly-list');
      const dailyList = document.getElementById('weather-daily-list');
      const secHourly = document.getElementById('weather-sec-hourly');
      const secDaily = document.getElementById('weather-sec-daily');
      const updEl = document.getElementById('weather-modal-updated');
      if (titleEl) titleEl.textContent = (cfg.city && cfg.city.label) || dict['weather-modal-title'] || 'Weather';
      if (descEl) descEl.textContent = message || '';
      if (iconEl) iconEl.textContent = icon || '!';
      if (tempEl) tempEl.textContent = '--';
      if (mHiLo) mHiLo.textContent = '--';
      if (mHum) mHum.textContent = '--';
      if (mWind) mWind.textContent = '--';
      if (mRain) mRain.textContent = '--';
      if (secHourly) secHourly.textContent = lang === 'ar' ? 'الساعات الـ 10 القادمة' : (lang === 'ru' ? 'Ближайшие 10 часов' : 'Next 10 Hours');
      if (secDaily) secDaily.textContent = lang === 'ar' ? 'توقعات الـ 5 أيام' : (lang === 'ru' ? 'Прогноз на 5 дней' : '5-Day Forecast');
      if (hourlyList) hourlyList.innerHTML = '';
      if (dailyList) dailyList.innerHTML = '';
      if (updEl) updEl.textContent = '';
      modal.style.display = 'flex';
    }

    function openWeatherForecastModal() {
      const modal = document.getElementById('weather-forecast-modal');
      if (!modal) return;
      const cfg = weatherConfig();
      var lang = (state.lang === 'ar' || state.lang === 'ru') ? state.lang : 'en';
      const dict = I18N[lang] || I18N['en'];
      if (!cfg.enabled) { renderWeatherModalMessage(dict['weather_modal_disabled'] || 'Weather is disabled.', '!'); return; }
      if (!cfg.city) { renderWeatherModalMessage(dict['weather_nocity'] || dict['weather_modal_no_city'] || 'Choose a city.', '!'); return; }
      let cache = null;
      try { cache = JSON.parse(localStorage.getItem('shine_weather_cache') || 'null'); } catch (e) { cache = null; }
      if (!cache || !cache.d) { renderWeatherModalMessage(dict['weather_modal_no_data'] || 'No weather data.', '!'); return; }
      const d = cache.d;
      const L = window.toLangDigits;
      if (!d.current || !d.daily ||
          !isFinite(Number(d.current.temperature_2m)) ||
          !isFinite(Number(d.current.weather_code)) ||
          !Array.isArray(d.daily.temperature_2m_max) || !d.daily.temperature_2m_max.length ||
          !Array.isArray(d.daily.temperature_2m_min) || !d.daily.temperature_2m_min.length ||
          !isFinite(Number(d.daily.temperature_2m_max[0])) || !isFinite(Number(d.daily.temperature_2m_min[0]))) {
        renderWeatherModalMessage(dict['weather_modal_error'] || 'Weather data could not be displayed.', '!'); return;
      }

      const now = Math.round(d.current.temperature_2m);
      const hi = Math.round(d.daily.temperature_2m_max[0]);
      const lo = Math.round(d.daily.temperature_2m_min[0]);
      const rain = d.daily.precipitation_probability_max ? (d.daily.precipitation_probability_max[0] || 0) : 0;
      const hum = (d.current.relative_humidity_2m !== undefined) ? Math.round(d.current.relative_humidity_2m) : null;
      const wind = (d.current.wind_speed_10m !== undefined) ? Math.round(d.current.wind_speed_10m) : null;
      const isOffline = (Date.now() - cache.t > WEATHER_MAX_AGE_MS) || (typeof navigator !== 'undefined' && navigator.onLine === false);

      const titleEl = document.getElementById('weather-modal-title');
      const descEl = document.getElementById('weather-modal-desc');
      const iconEl = document.getElementById('weather-modal-icon');
      const tempEl = document.getElementById('weather-modal-temp');
      const mHiLo = document.getElementById('weather-metric-hilo');
      const mHum = document.getElementById('weather-metric-hum');
      const mWind = document.getElementById('weather-metric-wind');
      const mRain = document.getElementById('weather-metric-rain');
      const secHourly = document.getElementById('weather-sec-hourly');
      const hourlyList = document.getElementById('weather-hourly-list');
      const secDaily = document.getElementById('weather-sec-daily');
      const dailyList = document.getElementById('weather-daily-list');
      const updEl = document.getElementById('weather-modal-updated');

      if (titleEl) titleEl.textContent = cfg.city.label || (dict['weather-modal-title'] || 'Weather');
      if (descEl) descEl.textContent = weatherConditionText(d.current.weather_code, lang);
      if (iconEl) iconEl.textContent = weatherIcon(d.current.weather_code, rain, d.current.is_day);
      if (tempEl) tempEl.textContent = L(now) + '\u00B0';

      const windUnit = lang === 'ar' ? 'كم/س' : (lang === 'ru' ? 'км/ч' : 'km/h');
      const humLbl = lang === 'ar' ? 'الرطوبة' : (lang === 'ru' ? 'Влажн.' : 'Humidity');
      const windLbl = lang === 'ar' ? 'الرياح' : (lang === 'ru' ? 'Ветер' : 'Wind');
      const rainLbl = lang === 'ar' ? 'المطر' : (lang === 'ru' ? 'Осадки' : 'Rain');

      if (mHiLo) mHiLo.textContent = '\u2191' + L(hi) + '\u00B0 / \u2193' + L(lo) + '\u00B0';
      if (mHum) mHum.textContent = '\uD83D\uDCA7 ' + humLbl + ': ' + (hum !== null ? (L(hum) + '%') : '--');
      if (mWind) mWind.textContent = '\uD83C\uDF2C ' + windLbl + ': ' + (wind !== null ? (L(wind) + ' ' + windUnit) : '--');
      if (mRain) mRain.textContent = '\u2602 ' + rainLbl + ': ' + L(Math.round(rain)) + '%';

      if (secHourly) secHourly.textContent = lang === 'ar' ? 'الساعات الـ 10 القادمة' : (lang === 'ru' ? 'Ближайшие 10 часов' : 'Next 10 Hours');
      if (secDaily) secDaily.textContent = lang === 'ar' ? 'توقعات الـ 5 أيام' : (lang === 'ru' ? 'Прогноз на 5 дней' : '5-Day Forecast');

      // Populate 10-hour horizontal rail
      if (hourlyList) {
        hourlyList.innerHTML = '';
        const h = d.hourly;
        if (h && Array.isArray(h.time) && Array.isArray(h.temperature_2m)) {
          const curHourIso = (d.current && d.current.time) ? String(d.current.time).slice(0, 13) : '';
          let startIdx = 0;
          if (curHourIso) {
            for (let i = 0; i < h.time.length; i++) {
              if (String(h.time[i]).slice(0, 13) >= curHourIso) { startIdx = i; break; }
            }
          }
          const count = Math.min(10, h.time.length - startIdx);
          const nowLbl = lang === 'ar' ? 'الآن' : (lang === 'ru' ? 'Сейчас' : 'Now');
          for (let j = 0; j < count; j++) {
            const idx = startIdx + j;
            const tRaw = String(h.time[idx] || '');
            const hh = tRaw.length >= 16 ? tRaw.slice(11, 16) : tRaw;
            const hTemp = Math.round(h.temperature_2m[idx]);
            const hCode = h.weather_code ? h.weather_code[idx] : d.current.weather_code;
            const hRain = h.precipitation_probability ? Math.round(h.precipitation_probability[idx] || 0) : 0;
            const hDay = h.is_day ? h.is_day[idx] : 1;
            const card = document.createElement('div');
            card.className = 'weather-hour-card';
            card.innerHTML =
              '<div class="weather-hour-time">' + (j === 0 ? nowLbl : L(hh)) + '</div>' +
              '<div class="weather-hour-ico">' + weatherIcon(hCode, hRain, hDay) + '</div>' +
              '<div class="weather-hour-temp">' + L(hTemp) + '\u00B0</div>' +
              '<div class="weather-hour-rain">' + (hRain > 0 ? (L(hRain) + '%') : '') + '</div>';
            hourlyList.appendChild(card);
          }
        }
      }

      // Populate 5-day vertical list with shared min-max thermal range bar
      if (dailyList) {
        dailyList.innerHTML = '';
        const dl = d.daily;
        const dayCount = Math.min(5, (dl.temperature_2m_max || []).length);
        let gMin = 999, gMax = -999;
        for (let k = 0; k < dayCount; k++) {
          const dLo = Math.round(dl.temperature_2m_min[k]);
          const dHi = Math.round(dl.temperature_2m_max[k]);
          if (dLo < gMin) gMin = dLo;
          if (dHi > gMax) gMax = dHi;
        }
        const span = Math.max(1, gMax - gMin);
        for (let k = 0; k < dayCount; k++) {
          const dLo = Math.round(dl.temperature_2m_min[k]);
          const dHi = Math.round(dl.temperature_2m_max[k]);
          const dCode = dl.weather_code ? dl.weather_code[k] : d.current.weather_code;
          const dRain = dl.precipitation_probability_max ? Math.round(dl.precipitation_probability_max[k] || 0) : 0;
          const dDate = (dl.time && dl.time[k]) ? dl.time[k] : '';
          const leftPct = Math.max(0, Math.min(92, ((dLo - gMin) / span) * 100));
          const widthPct = Math.max(8, Math.min(100 - leftPct, ((dHi - dLo) / span) * 100));
          const row = document.createElement('div');
          row.className = 'weather-day-row';
          row.innerHTML =
            '<div class="weather-day-name">' + weatherShortDay(dDate, k, lang) + '</div>' +
            '<div class="weather-day-ico-wrap"><span class="weather-day-ico">' + weatherIcon(dCode, dRain, 1) + '</span>' +
            (dRain >= 15 ? '<span class="weather-day-rain">' + L(dRain) + '%</span>' : '') + '</div>' +
            '<div class="weather-day-lo">' + L(dLo) + '\u00B0</div>' +
            '<div class="weather-range-track"><div class="weather-range-fill" style="left:' + leftPct.toFixed(1) + '%;width:' + widthPct.toFixed(1) + '%;"></div></div>' +
            '<div class="weather-day-hi">' + L(dHi) + '\u00B0</div>';
          dailyList.appendChild(row);
        }
      }

      if (updEl) {
        const dt = new Date(cache.t || Date.now());
        const tStr = L(dt.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }));
        updEl.textContent = (dict['weather_updated'] || 'Last updated: {t}').replace('{t}', tStr) + (isOffline ? (' \u2022 ' + (dict['weather_offline'] || 'Offline')) : '');
      }
      modal.style.display = 'flex';
    }
    window.openWeatherForecastModal = openWeatherForecastModal;

    function closeWeatherForecastModal(e) {
      if (!e || e.target.id === 'weather-forecast-modal') {
        const modal = document.getElementById('weather-forecast-modal');
        if (modal) modal.style.display = 'none';
      }
    }
    window.closeWeatherForecastModal = closeWeatherForecastModal;

    window.onWeatherData = function (text) {
      if (!text) { renderWeather(); return; }
      try {
        const d = JSON.parse(text);
        if (!d || !d.current || !d.daily || !Array.isArray(d.daily.temperature_2m_max)) return;
        localStorage.setItem('shine_weather_cache', JSON.stringify({ t: Date.now(), d: d }));
      } catch (e) { return; }
      renderWeather();
    };

    function refreshWeather(force) {
      const cfg = weatherConfig();
      if (!cfg.enabled || !cfg.city) { renderWeather(); return; }
      let cache = null;
      try { cache = JSON.parse(localStorage.getItem('shine_weather_cache') || 'null'); } catch (e) {}
      const hasRichData = !!(cache && cache.d && cache.d.hourly && cache.d.daily && Array.isArray(cache.d.daily.time) && cache.d.daily.time.length >= 5);
      if (!force && hasRichData && cache && Date.now() - cache.t < WEATHER_REFRESH_MS) { renderWeather(); return; }
      const lat = Number(cfg.city.lat), lon = Number(cfg.city.lon);
      if (window.AndroidBridge && window.AndroidBridge.fetchWeather) {
        try { window.AndroidBridge.fetchWeather(lat, lon); } catch (e) {}
      } else {
        // Desktop browser preview: ask Open-Meteo directly.
        fetch('https://api.open-meteo.com/v1/forecast?latitude=' + lat.toFixed(3) + '&longitude=' + lon.toFixed(3) +
          '&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code,is_day' +
          '&hourly=temperature_2m,precipitation_probability,weather_code,is_day' +
          '&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max' +
          '&timezone=auto&forecast_days=5&forecast_hours=12')
          .then(function (r) { return r.ok ? r.text() : null; }).then(window.onWeatherData).catch(function () { renderWeather(); });
      }
    }
    window.refreshWeather = refreshWeather;

    function renderWeatherSettings() {
      const cfg = weatherConfig();
      const dict = I18N[state.lang] || I18N['en'];
      const chk = document.getElementById('chk-weather');
      if (chk) chk.checked = !!cfg.enabled;
      const opts = document.querySelector('.weather-options');
      if (opts) opts.style.display = cfg.enabled ? '' : 'none';
      const cur = document.getElementById('weather-city-current');
      if (cur) cur.textContent = cfg.city ? (dict['weather_city'] || 'City: {c}').replace('{c}', cfg.city.label) : (dict['weather_nocity'] || 'Type your city and press Find');
      const weatherCard = document.querySelector('.weather-card.win11-expander');
      if (weatherCard && typeof titanSyncMasterExpander === 'function') titanSyncMasterExpander(weatherCard, 'weather', !!cfg.enabled);
      /* noop */
      if (typeof titanUpdateExpanderSummaries === 'function') titanUpdateExpanderSummaries();
    }

    window.renderWeatherSettings = renderWeatherSettings;

    function onWeatherToggle() {
      const cfg = weatherConfig();
      const chk = document.getElementById('chk-weather');
      cfg.enabled = !!(chk && chk.checked);
      saveWeatherConfig(cfg);
      renderWeatherSettings();
      refreshWeather(true);
      const weatherCard = document.querySelector('.weather-card.win11-expander');
      if (weatherCard) {
        titanSyncMasterExpander(weatherCard, 'weather', cfg.enabled);
        if (cfg.enabled) {
          titanApplyExpanderState(weatherCard, true);
          titanWriteExpanderState('weather', true);
        }
      }
    }
    window.onWeatherToggle = onWeatherToggle;

    function findWeatherCity() {
      const input = document.getElementById('weather-city-input');
      const q = input ? input.value.trim() : '';
      if (!q) return;
      const lang = state.lang || 'en';
      if (window.AndroidBridge && window.AndroidBridge.searchWeatherCity) {
        try { window.AndroidBridge.searchWeatherCity(q, lang); } catch (e) {}
      } else {
        fetch('https://geocoding-api.open-meteo.com/v1/search?count=5&format=json&language=' + lang + '&name=' + encodeURIComponent(q))
          .then(function (r) { return r.ok ? r.text() : null; }).then(window.onWeatherCities).catch(function () { window.onWeatherCities(null); });
      }
    }
    window.findWeatherCity = findWeatherCity;

    window.onWeatherCities = function (text) {
      const box = document.getElementById('weather-city-results');
      if (!box) return;
      box.textContent = '';
      weatherCityResults = [];
      try {
        const d = text ? JSON.parse(text) : null;
        (d && Array.isArray(d.results) ? d.results : []).slice(0, 5).forEach(function (r) {
          if (typeof r.latitude !== 'number' || typeof r.longitude !== 'number') return;
          const label = [r.name, r.admin1, r.country].filter(function (x) { return typeof x === 'string' && x; }).join(', ');
          weatherCityResults.push({ label: label.slice(0, 80), lat: r.latitude, lon: r.longitude });
        });
      } catch (e) {}
      const dict = I18N[state.lang] || I18N['en'];
      if (!weatherCityResults.length) {
        box.textContent = dict['weather_notfound'] || 'City not found (or no internet)';
        return;
      }
      weatherCityResults.forEach(function (c, i) {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'settings-btn';
        b.textContent = c.label;
        b.onclick = function () { chooseWeatherCity(i); };
        box.appendChild(b);
      });
    };

    function chooseWeatherCity(i) {
      const c = weatherCityResults[i];
      if (!c) return;
      const cfg = weatherConfig();
      cfg.city = c;
      saveWeatherConfig(cfg);
      try { localStorage.removeItem('shine_weather_cache'); } catch (e) {}
      const box = document.getElementById('weather-city-results');
      if (box) box.textContent = '';
      renderWeatherSettings();
      refreshWeather(true);
    }

    setTimeout(function () { renderWeatherSettings(); refreshWeather(false); }, 4000);
    setInterval(function () { refreshWeather(false); }, 5 * 60 * 1000);

    function onAutoBootChanged(enabled) {
      state.autoBoot = enabled;
      if (window.AndroidBridge && typeof window.AndroidBridge.setAutoBoot === 'function') {
        window.AndroidBridge.setAutoBoot(enabled);
      }
      showLauncherToast((state.lang === 'ar' ? '\u0627\u0644\u062A\u0634\u063A\u064A\u0644 \u0627\u0644\u062A\u0644\u0642\u0627\u0626\u064A: ' : 'Auto-Start: ') + (enabled ? (state.lang === 'ar' ? '\u0645\u0641\u0639\u0644' : 'ON') : (state.lang === 'ar' ? '\u0645\u0639\u0637\u0644' : 'OFF')));
    }

    function onWatchdogChanged(enabled) {
      if (window.AndroidBridge && typeof window.AndroidBridge.setWatchdogEnabled === 'function') {
        window.AndroidBridge.setWatchdogEnabled(enabled);
      }
      showLauncherToast((state.lang === 'ar' ? '\u062D\u0645\u0627\u064A\u0629 \u0625\u0639\u0627\u062F\u0629 \u0627\u0644\u062A\u0634\u063A\u064A\u0644: ' : 'Crash Loop Breaker: ') + (enabled ? (state.lang === 'ar' ? '\u0645\u0641\u0639\u0644' : 'ENABLED') : (state.lang === 'ar' ? '\u0645\u0639\u0637\u0644' : 'DISABLED')));
    }

    function onOfflineTimeGuardChanged(enabled) {
      state.offlineTimeGuard = !!enabled;
      updateOfflineTimeUi(!!enabled, state.offlineTzMode || 'auto');
      if (window.AndroidBridge && typeof window.AndroidBridge.setOfflineTimeGuard === 'function') {
        window.AndroidBridge.setOfflineTimeGuard(!!enabled);
      }
      showLauncherToast((state.lang === 'ar' ? '\u062A\u062B\u0628\u064A\u062A \u0627\u0644\u062A\u0648\u0642\u064A\u062A \u0627\u0644\u0645\u062D\u0644\u064A: ' : 'Offline Time Guard: ') + (enabled ? (state.lang === 'ar' ? '\u0645\u0641\u0639\u0644' : 'ON') : (state.lang === 'ar' ? '\u0645\u0639\u0637\u0644' : 'OFF')));
    }
    window.onOfflineTimeGuardChanged = onOfflineTimeGuardChanged;

    function setOfflineTzMode(mode) {
      const norm = (mode === 'utc2' || mode === 'utc3' || mode === 'utc4') ? mode : 'auto';
      state.offlineTzMode = norm;
      updateOfflineTimeUi(state.offlineTimeGuard !== false, norm);
      if (window.AndroidBridge && typeof window.AndroidBridge.setOfflineTimeZoneMode === 'function') {
        window.AndroidBridge.setOfflineTimeZoneMode(norm);
      }
    }
    window.setOfflineTzMode = setOfflineTzMode;

    /* ========================================================
       LOW FUEL WARNING
       The car-side check is in Java (FuelWarningMonitor). Java calls
       window.showFuelWarning(level, pct) when a level is reached while the
       launcher is on screen. Settings: fuelWarnEnabled + fuelWarnLevels.
       ======================================================== */
    var FUEL_WARN_DEFAULT_LEVELS = [25, 15];
    var FUEL_WARN_AUTO_CLOSE_MS = 20000;
    var fuelWarnLevels = FUEL_WARN_DEFAULT_LEVELS.slice();
    var fuelWarnTimer = null;

    function renderFuelWarnLevels() {
      for (let i = 0; i < 2; i++) {
        const el = document.getElementById('fuel-warn-level-' + i);
        if (el) el.innerText = window.toLangDigits(fuelWarnLevels[i]) + (state.lang === 'ar' ? '\u066A' : '%');
      }
    }

    // Upper level: 10-95%. Lower level: 5% up to 5% below the upper one.
    function stepFuelWarnLevel(index, delta) {
      const next = fuelWarnLevels.slice();
      next[index] = next[index] + delta;
      if (index === 0) next[0] = Math.max(next[1] + 5, Math.min(95, next[0]));
      else next[1] = Math.max(5, Math.min(next[0] - 5, next[1]));
      fuelWarnLevels = next;
      renderFuelWarnLevels();
      /* noop */
      if (typeof titanUpdateExpanderSummaries === 'function') titanUpdateExpanderSummaries();
    }

    function applyFuelWarnSettings(s) {
      const chk = document.getElementById('chk-fuel-warn');
      if (chk) chk.checked = (s.fuelWarnEnabled !== false);
      const chkVoice = document.getElementById('chk-fuel-voice');
      if (chkVoice) chkVoice.checked = (s.fuelWarnVoice !== false);
      if (Array.isArray(s.fuelWarnLevels) && s.fuelWarnLevels.length >= 2) {
        const hi = Math.round(Number(s.fuelWarnLevels[0]));
        const lo = Math.round(Number(s.fuelWarnLevels[1]));
        if (hi >= 10 && hi <= 95 && lo >= 5 && lo <= hi - 5) fuelWarnLevels = [hi, lo];
      }
      renderFuelWarnLevels();
      onFuelWarnToggle();
    }

    // When the switch is off, hide the levels and the Try button so the card is one line.
    function onFuelWarnToggle(userInitiated) {
      const chk = document.getElementById('chk-fuel-warn');
      const levels = document.querySelector('.fuel-warn-levels');
      if (levels) levels.style.display = (chk && !chk.checked) ? 'none' : '';
      const fuelCard = document.querySelector('.fuel-warn-card.win11-expander');
      if (fuelCard) titanSyncMasterExpander(fuelCard, 'fuel', !!(chk && chk.checked));
      if (userInitiated && chk && chk.checked && typeof titanMaybeShowOverlayHint === 'function') titanMaybeShowOverlayHint();
      /* noop */
      if (typeof titanUpdateExpanderSummaries === 'function') titanUpdateExpanderSummaries();
    }

    function stripAlertEmoji(s) {
      return String(s || '').replace(/^[\u26A0\u26FD\uFE0F\s]+/, '').trim();
    }

    function renderFuelWarning() {
      if (!fuelWarnRenderState) return;
      const level = fuelWarnRenderState.level;
      const pct = fuelWarnRenderState.pct;
      const dict = I18N[state.lang] || I18N['en'];
      const ar = state.lang === 'ar';
      const fmt = (v) => window.toLangDigits(Math.round(v || 0));
      const iconEl = document.getElementById('fuel-warn-icon');
      const title = document.getElementById('fuel-warn-title');
      const pill = document.getElementById('fuel-warn-pill');
      const msg = document.getElementById('fuel-warn-msg');
      const actions = document.getElementById('fuel-warn-actions');
      if (iconEl) iconEl.innerText = '\u26FD';
      if (title) title.innerText = stripAlertEmoji(dict['fuelwarn_title_tpl'] || 'Low fuel');
      if (pill) pill.innerText = fmt(pct) + '%';
      const urgent = !!fuelWarnRenderState.urgent;
      const tpl = urgent ? (dict['fuelwarn_body_soon_tpl'] || 'Fuel tank is at {p}%.\nRefuel soon.')
                         : (dict['fuelwarn_body_tpl'] || 'Fuel tank is at {p}%.');
      if (msg) msg.innerText = tpl.replace('{p}', fmt(pct));
      const box = document.getElementById('fuel-warn-box');
      if (box) {
        box.classList.remove('is-speed-alert');
        box.classList.toggle('critical', urgent);
        box.classList.toggle('alert-danger', urgent);
        box.classList.toggle('alert-amber', !urgent);
        box.classList.toggle('rtl-mode', ar);
        box.classList.toggle('ltr-mode', !ar);
      }
      const tpmsDiagram = document.getElementById('tpms-warn-diagram');
      if (tpmsDiagram) tpmsDiagram.style.display = 'none';
      if (actions) actions.style.display = 'flex';
      const muteBtn = document.getElementById('fuel-warn-mute');
      if (muteBtn) {
        muteBtn.innerText = dict['fuel-warn-mute'] || 'Mute for trip';
        muteBtn.style.display = '';
      }
      const findBtn = document.getElementById('fuel-warn-find');
      if (findBtn) {
        findBtn.innerText = dict['fuel-warn-find'] || 'Find a petrol station';
        findBtn.onclick = findFuelStation;
        findBtn.style.display = urgent ? '' : 'none';
      }
    }

    function showFuelWarning(level, pct) {
      const modal = document.getElementById('fuel-warn-modal');
      if (!modal) return;
      const urgent = level <= Math.min.apply(null, fuelWarnLevels);
      fuelWarnRenderState = { level: level, pct: pct, urgent: urgent };
      tyreWarnRenderState = null;
      speedAlertRenderState = null;
      sharedWarningKind = 'fuel';
      renderFuelWarning();
      modal.style.display = 'flex';
      if (fuelWarnTimer) clearTimeout(fuelWarnTimer);
      fuelWarnTimer = setTimeout(closeFuelWarning, FUEL_WARN_AUTO_CLOSE_MS);
      if (typeof requestRender === 'function') requestRender();
    }
    window.showFuelWarning = showFuelWarning;
    window.renderFuelWarning = renderFuelWarning;

    function muteFuelWarningForTrip() {
      closeFuelWarning();
      if (window.AndroidBridge && typeof window.AndroidBridge.muteFuelWarningForTrip === 'function') {
        try { window.AndroidBridge.muteFuelWarningForTrip(); } catch (e) {}
      }
      const dict = I18N[state.lang] || I18N['en'];
      if (typeof showLauncherToast === 'function') {
        showLauncherToast(dict['fuel_muted_toast'] || 'Low fuel warning muted for this trip', 2800);
      }
    }
    window.muteFuelWarningForTrip = muteFuelWarningForTrip;

    function closeFuelWarning(e) {
      if (e && e.target && e.target.id !== 'fuel-warn-modal') return;
      const modal = document.getElementById('fuel-warn-modal');
      if (modal) modal.style.display = 'none';
      if (fuelWarnTimer) { clearTimeout(fuelWarnTimer); fuelWarnTimer = null; }
      if (speedAlertTimer) { clearTimeout(speedAlertTimer); speedAlertTimer = null; }
      const closingKind = sharedWarningKind;
      sharedWarningKind = null;
      speedAlertRenderState = null;
      fuelWarnRenderState = null;
      tyreWarnRenderState = null;
      if (closingKind === 'speed' && window.AndroidBridge && typeof window.AndroidBridge.dismissSpeedAlert === 'function') {
        try { window.AndroidBridge.dismissSpeedAlert(); } catch (bridgeErr) {}
      }
    }
    window.closeFuelWarning = closeFuelWarning;

    // Closes the popup and opens the map app searching for nearby petrol stations.
    function findFuelStation() {
      closeFuelWarning();
      if (window.AndroidBridge && window.AndroidBridge.openFuelStationSearch) {
        try { window.AndroidBridge.openFuelStationSearch(state.lang || 'en'); } catch (e) {}
      }
    }
    window.findFuelStation = findFuelStation;

    /* ========================================================
       TYRE PRESSURE WARNING (Indirect ABS TPMS: Normal / Warning)
       The check is in Java (TyreWarningMonitor). Java calls
       window.showTyreWarning(['general'] or ['fl', ...]) when TPMS warns.
       Settings: tyreWarnEnabled + tyreWarnVoice.
       ======================================================== */
    function renderTyreWarning() {
      if (!tyreWarnRenderState) return;
      const tyres = tyreWarnRenderState.tyres || [];
      const dict = I18N[state.lang] || I18N['en'];
      const ar = state.lang === 'ar';
      const posList = tyres.map(function (t) { return (typeof t === 'string') ? t : (t && t.pos ? t.pos : ''); }).filter(Boolean);
      const isGeneral = posList.length === 0 || posList.indexOf('general') !== -1;
      const list = posList.map(function (pos) {
        return dict['tyre_' + pos] || pos;
      }).join(ar ? '، ' : ', ');
      const iconEl = document.getElementById('fuel-warn-icon');
      const title = document.getElementById('fuel-warn-title');
      const pill = document.getElementById('fuel-warn-pill');
      const msg = document.getElementById('fuel-warn-msg');
      const actions = document.getElementById('fuel-warn-actions');
      if (iconEl) iconEl.innerText = '\u26A0';
      if (title) title.innerText = stripAlertEmoji(dict['tyrewarn_title_tpl'] || 'Tyre Pressure Warning');
      if (pill) pill.innerText = isGeneral ? 'TPMS' : list;
      if (msg) {
        msg.innerText = isGeneral
          ? (dict['tyrewarn_body_general'] || 'Low tyre pressure warning from vehicle.\nPlease check all tyres and reset TPMS.')
          : (dict['tyrewarn_body_tpl'] || 'Abnormal tyre status: {list}.\nPlease check the tyres and reset TPMS.').replace('{list}', list);
      }
      const box = document.getElementById('fuel-warn-box');
      if (box) {
        box.classList.remove('is-speed-alert', 'alert-danger');
        box.classList.add('critical', 'alert-amber');
        box.classList.toggle('rtl-mode', ar);
        box.classList.toggle('ltr-mode', !ar);
      }
      const muteBtn = document.getElementById('fuel-warn-mute');
      if (muteBtn) muteBtn.style.display = 'none';
      if (actions) actions.style.display = 'flex';
      const tpmsDiagram = document.getElementById('tpms-warn-diagram');
      if (tpmsDiagram) {
        tpmsDiagram.style.display = 'none';
        ['fl', 'fr', 'rl', 'rr'].forEach(function (pos) {
          const icon = document.getElementById('tpms-warn-icon-' + pos);
          if (icon) icon.classList.toggle('warn', isGeneral || posList.indexOf(pos) !== -1);
        });
      }
      const findBtn = document.getElementById('fuel-warn-find');
      if (findBtn) {
        findBtn.innerText = dict['tyre-warn-open-tpms'] || 'TPMS Screen';
        findBtn.onclick = function () {
          closeFuelWarning();
          if (typeof closeSettings === 'function') closeSettings();
          if (typeof openTpmsModal === 'function') openTpmsModal();
        };
        findBtn.style.display = '';
      }
    }

    function showTyreWarning(tyres) {
      const modal = document.getElementById('fuel-warn-modal');
      if (!modal || !Array.isArray(tyres) || !tyres.length) return;
      tyreWarnRenderState = { tyres: tyres.slice() };
      fuelWarnRenderState = null;
      speedAlertRenderState = null;
      sharedWarningKind = 'tyre';
      renderTyreWarning();
      modal.style.display = 'flex';
      if (fuelWarnTimer) clearTimeout(fuelWarnTimer);
      fuelWarnTimer = setTimeout(closeFuelWarning, FUEL_WARN_AUTO_CLOSE_MS);
      if (typeof requestRender === 'function') requestRender();
    }
    window.showTyreWarning = showTyreWarning;
    window.renderTyreWarning = renderTyreWarning;

    /* ========================================================
       SPEED ALERT
       ======================================================== */
    var SPEED_ALERT_DEFAULT = 120;
    var SPEED_ALERT_MIN = 40;
    var SPEED_ALERT_MAX = 200;
    var speedAlertLimit = SPEED_ALERT_DEFAULT;
    var speedAlertMode = 'fixed';
    var speedAlertCooldownSec = 60;
    var speedAlertTimer = null;

    function renderSpeedAlertLimit() {
      const el = document.getElementById('speed-alert-limit');
      const dict = I18N[state.lang] || I18N['en'];
      if (el) el.innerText = window.toLangDigits(speedAlertLimit) + ' ' + (dict['speed_unit'] || 'km/h');
      const btnFixed = document.getElementById('btn-speed-mode-fixed');
      const btnAdapt = document.getElementById('btn-speed-mode-adaptive');
      if (btnFixed) btnFixed.classList.toggle('active', speedAlertMode !== 'adaptive');
      if (btnAdapt) btnAdapt.classList.toggle('active', speedAlertMode === 'adaptive');
      const stepper = document.getElementById('speed-limit-stepper-wrap');
      if (stepper) stepper.classList.toggle('dimmed', speedAlertMode === 'adaptive');
      [30, 60, 120].forEach(function (cd) {
        const b = document.getElementById('btn-speed-cd-' + cd);
        if (b) b.classList.toggle('active', speedAlertCooldownSec === cd);
      });
      /* noop */
      if (typeof titanUpdateExpanderSummaries === 'function') titanUpdateExpanderSummaries();
    }

    function setSpeedAlertMode(mode) {
      speedAlertMode = (mode === 'adaptive') ? 'adaptive' : 'fixed';
      renderSpeedAlertLimit();
    }
    window.setSpeedAlertMode = setSpeedAlertMode;

    function setSpeedAlertCooldown(sec) {
      speedAlertCooldownSec = (sec === 30 || sec === 120) ? sec : 60;
      renderSpeedAlertLimit();
    }
    window.setSpeedAlertCooldown = setSpeedAlertCooldown;

    function stepSpeedAlert(delta) {
      speedAlertLimit = Math.max(SPEED_ALERT_MIN, Math.min(SPEED_ALERT_MAX, speedAlertLimit + delta));
      renderSpeedAlertLimit();
    }

    function hideSpeedAlert() {
      const box = document.getElementById('fuel-warn-box');
      if (speedAlertTimer) { clearTimeout(speedAlertTimer); speedAlertTimer = null; }
      if (box && box.classList.contains('is-speed-alert')) {
        box.classList.remove('is-speed-alert');
        closeFuelWarning();
      }
    }
    window.hideSpeedAlert = hideSpeedAlert;

    var sharedWarningKind = null;
    var speedAlertRenderState = null;
    var fuelWarnRenderState = null;
    var tyreWarnRenderState = null;
    var SPEED_POPUP_DURATION_MS = 10000;

    function renderSpeedAlert() {
      if (!speedAlertRenderState) return;
      const limit = speedAlertRenderState.limit;
      const isRoadLimit = !!speedAlertRenderState.isRoadLimit;
      const dict = I18N[state.lang] || I18N['en'];
      const ar = state.lang === 'ar';
      const key = isRoadLimit ? 'speedalert_road_tpl' : 'speedalert_tpl';
      const fallback = isRoadLimit ? 'Exceeded road limit {s} km/h' : 'Speed over {s} km/h';
      const safeLimit = (typeof limit === 'number' && isFinite(limit)) ? limit : (limit || 0);
      const text = stripAlertEmoji((dict[key] || fallback).replace('{s}', window.toLangDigits(safeLimit)));
      const iconEl = document.getElementById('fuel-warn-icon');
      const title = document.getElementById('fuel-warn-title');
      const pill = document.getElementById('fuel-warn-pill');
      const msg = document.getElementById('fuel-warn-msg');
      const actions = document.getElementById('fuel-warn-actions');
      const muteBtn = document.getElementById('fuel-warn-mute');
      const findBtn = document.getElementById('fuel-warn-find');
      if (iconEl) iconEl.innerText = '\u26A0';
      if (title) title.innerText = dict['speedalert_title'] || (ar ? 'تنبيه السرعة' : (state.lang === 'ru' ? 'Превышение скорости' : 'Speed Alert'));
      if (pill) pill.innerText = window.toLangDigits(safeLimit) + ' ' + (dict['speed_unit'] || 'km/h');
      if (msg) msg.innerText = text;
      const box = document.getElementById('fuel-warn-box');
      if (box) {
        box.classList.remove('alert-amber');
        box.classList.add('critical', 'alert-danger', 'is-speed-alert');
        box.classList.toggle('rtl-mode', ar);
        box.classList.toggle('ltr-mode', !ar);
      }
      if (actions) actions.style.display = 'none';
      if (muteBtn) muteBtn.style.display = 'none';
      if (findBtn) findBtn.style.display = 'none';
    }

    function showSpeedAlert(limit, isRoadLimit, isPreview) {
      const modal = document.getElementById('fuel-warn-modal');
      if (!modal) return;
      speedAlertRenderState = { limit: limit, isRoadLimit: !!isRoadLimit, isPreview: !!isPreview };
      fuelWarnRenderState = null;
      tyreWarnRenderState = null;
      sharedWarningKind = 'speed';
      renderSpeedAlert();
      modal.style.display = 'flex';
      const dur = SPEED_POPUP_DURATION_MS;
      if (fuelWarnTimer) clearTimeout(fuelWarnTimer);
      fuelWarnTimer = setTimeout(closeFuelWarning, dur);
      if (speedAlertTimer) clearTimeout(speedAlertTimer);
      speedAlertTimer = setTimeout(function () { speedAlertTimer = null; }, dur);
      if (typeof requestRender === 'function') requestRender();
    }
    window.showSpeedAlert = showSpeedAlert;
    window.renderSpeedAlert = renderSpeedAlert;

    function renderActiveSharedWarning() {
      const modal = document.getElementById('fuel-warn-modal');
      if (!modal || modal.style.display !== 'flex' || !sharedWarningKind) return;
      if (sharedWarningKind === 'fuel') renderFuelWarning();
      else if (sharedWarningKind === 'tyre') renderTyreWarning();
      else if (sharedWarningKind === 'speed') renderSpeedAlert();
    }
    window.renderActiveSharedWarning = renderActiveSharedWarning;

    // "Try" button: the banner here, and the voice or chime in the car.
    function previewSpeedAlert() {
      showSpeedAlert(speedAlertLimit, speedAlertMode === 'adaptive', true);
      const chkVoice = document.getElementById('chk-speed-voice');
      const voice = !chkVoice || chkVoice.checked;
      if (window.AndroidBridge && window.AndroidBridge.previewSpeedAlert) {
        try { window.AndroidBridge.previewSpeedAlert(speedAlertLimit, voice, state.lang || 'en'); } catch (e) {}
      }
    }

    // When the switch is off, hide the speed, Try and Voice so the card is one line.
    function onSpeedAlertToggle(userInitiated) {
      const chk = document.getElementById('chk-speed-alert');
      const opts = document.querySelector('.speed-alert-options');
      if (opts) opts.style.display = (chk && !chk.checked) ? 'none' : '';
      const speedCard = document.querySelector('.speed-alert-card.win11-expander');
      if (speedCard) titanSyncMasterExpander(speedCard, 'speed', !!(chk && chk.checked));
      if (userInitiated && chk && chk.checked && typeof titanMaybeShowOverlayHint === 'function') titanMaybeShowOverlayHint();
      /* noop */
      if (typeof titanUpdateExpanderSummaries === 'function') titanUpdateExpanderSummaries();
    }

    function applySpeedAlertSettings(s) {
      const chk = document.getElementById('chk-speed-alert');
      if (chk) chk.checked = (s.speedAlertEnabled === true);
      const v = Math.round(Number(s.speedAlertLimit));
      if (isFinite(v) && v >= SPEED_ALERT_MIN && v <= SPEED_ALERT_MAX) speedAlertLimit = v;
      const chkVoice = document.getElementById('chk-speed-voice');
      if (chkVoice) chkVoice.checked = (s.speedAlertVoice !== false);
      speedAlertMode = (s.speedAlertMode === 'adaptive') ? 'adaptive' : 'fixed';
      const cd = Math.round(Number(s.speedAlertCooldownSec));
      speedAlertCooldownSec = (cd === 30 || cd === 120) ? cd : 60;
      renderSpeedAlertLimit();
      onSpeedAlertToggle();
    }

    function onModeSourceToggle(checked) {
      // Save immediately: the native MODE handler reads user_settings and a
      // driver may press MODE right after closing this switch.
      if (typeof titanAutoSaveNow === 'function') titanAutoSaveNow();
      else if (typeof titanScheduleAutoSave === 'function') titanScheduleAutoSave();
    }

    // "Try" button: an example general TPMS popup, and the voice in the car.
    function previewTyreWarning() {
      showTyreWarning(['general']);
      const chkVoice = document.getElementById('chk-tyre-voice');
      if ((!chkVoice || chkVoice.checked) && window.AndroidBridge && window.AndroidBridge.previewTyreWarningVoice) {
        try { window.AndroidBridge.previewTyreWarningVoice(state.lang || 'en'); } catch (e) {}
      }
    }

    // When the switch is off, hide Try and Voice so the card is one line.
    function onTyreWarnToggle(userInitiated) {
      const chk = document.getElementById('chk-tyre-warn');
      const opts = document.querySelector('.tyre-warn-options');
      if (opts) opts.style.display = (chk && !chk.checked) ? 'none' : '';
      const tyreCard = document.querySelector('.tyre-warn-card.win11-expander');
      if (tyreCard) titanSyncMasterExpander(tyreCard, 'tyre', !!(chk && chk.checked));
      if (userInitiated && chk && chk.checked && typeof titanMaybeShowOverlayHint === 'function') titanMaybeShowOverlayHint();
      /* noop */
      if (typeof titanUpdateExpanderSummaries === 'function') titanUpdateExpanderSummaries();
    }

    function applyTyreWarnSettings(s) {
      const chk = document.getElementById('chk-tyre-warn');
      if (chk) chk.checked = (s.tyreWarnEnabled !== false);
      const chkVoice = document.getElementById('chk-tyre-voice');
      if (chkVoice) chkVoice.checked = (s.tyreWarnVoice !== false);
      onTyreWarnToggle();
    }

    // "Try" button in Settings: shows the popup for the lower level, so the driver can see it.
    function previewFuelWarning() {
      showFuelWarning(fuelWarnLevels[1], fuelWarnLevels[1]);
      // Also say it out loud (in the car), if the Voice switch is on.
      const chkVoice = document.getElementById('chk-fuel-voice');
      if ((!chkVoice || chkVoice.checked) && window.AndroidBridge && window.AndroidBridge.previewFuelWarningVoice) {
        try { window.AndroidBridge.previewFuelWarningVoice(true, fuelWarnLevels[1], state.lang || 'en'); } catch (e) {}
      }
    }

    // Java tells us whether the words were spoken; if not, explain why only a chime was heard.
    window.onFuelVoicePreviewResult = function (spoken) {
      if (spoken) return;
      const dict = I18N[state.lang] || I18N['en'];
      if (typeof showLauncherToast === 'function') showLauncherToast(dict['fuelwarn_novoice'] || 'No voice for this language', 4000);
    };

    function collectSettings() {
      const chkAutoBoot = document.getElementById('chk-auto-boot');
      const chkWatchdog = document.getElementById('chk-watchdog');
      const chkOfflineTime = document.getElementById('chk-offline-time-guard');
      const chkFuelWarn = document.getElementById('chk-fuel-warn');
      const chkFuelVoice = document.getElementById('chk-fuel-voice');
      const chkTyreWarn = document.getElementById('chk-tyre-warn');
      const chkTyreVoice = document.getElementById('chk-tyre-voice');
      const chkSpeedAlert = document.getElementById('chk-speed-alert');
      const chkModeSource = document.getElementById('chk-mode-source');
      const chkSpeedVoice = document.getElementById('chk-speed-voice');
      const chkDl1 = document.getElementById('chk-dl-1');
      const chkDl2 = document.getElementById('chk-dl-2');
      const chkDl3 = document.getElementById('chk-dl-3');

      return {
        lang: state.lang,
        numFormat: state.numFormat || 'western',
        defaultPage: state.defaultPage || 'main',
        carColor: state.carColor,
        roofOption: state.roofOption,
        lipOption: state.lipOption,
        seatOption: state.seatOption,
        plateText: state.plateText,
        speedLock: chkDl1 ? chkDl1.checked : false,
        walkLock: chkDl2 ? chkDl2.checked : false,
        offUnlock: chkDl3 ? chkDl3.checked : false,
        sc360: collectSc360Settings(),
        autoBoot: chkAutoBoot ? chkAutoBoot.checked : true,
        watchdogEnabled: chkWatchdog ? chkWatchdog.checked : true,
        offlineTimeGuard: chkOfflineTime ? chkOfflineTime.checked : (state.offlineTimeGuard !== false),
        offlineTzMode: state.offlineTzMode || 'auto',
        fuelWarnEnabled: chkFuelWarn ? chkFuelWarn.checked : true,
        fuelWarnLevels: fuelWarnLevels.slice(),
        fuelWarnVoice: chkFuelVoice ? chkFuelVoice.checked : true,
        tyreWarnEnabled: chkTyreWarn ? chkTyreWarn.checked : true,
        tyreWarnVoice: chkTyreVoice ? chkTyreVoice.checked : true,
        speedAlertEnabled: chkSpeedAlert ? chkSpeedAlert.checked : false,
        modeSourceCycle: chkModeSource ? chkModeSource.checked : false,
        speedAlertLimit: speedAlertLimit,
        speedAlertVoice: chkSpeedVoice ? chkSpeedVoice.checked : true,
        speedAlertMode: speedAlertMode,
        speedAlertCooldownSec: speedAlertCooldownSec,
        tripAAutoReset: !!state.tripAAutoReset,
        uiThemeMode: uiThemeMode,
        uiAccent: uiAccentId,
        widgetLayoutLocked: !!state.widgetLayoutLocked
      };
    }

    function persistSettings(settings) {
      const jsonStr = JSON.stringify(settings);
      try {
        localStorage.setItem('shine_cockpit_settings', jsonStr);
        localStorage.setItem('shine_cockpit_lang', state.lang);
      } catch(e) {}

      if (window.AndroidBridge && window.AndroidBridge.saveSettings) {
        window.AndroidBridge.saveSettings(jsonStr);
      }
      if (window.AndroidBridge && window.AndroidBridge.setAutoBoot) {
        window.AndroidBridge.setAutoBoot(settings.autoBoot);
      }
      if (window.AndroidBridge && window.AndroidBridge.setWatchdogEnabled) {
        window.AndroidBridge.setWatchdogEnabled(settings.watchdogEnabled);
      }
      if (window.AndroidBridge && window.AndroidBridge.setOfflineTimeGuard) {
        window.AndroidBridge.setOfflineTimeGuard(settings.offlineTimeGuard);
      }
      if (window.AndroidBridge && window.AndroidBridge.setOfflineTimeZoneMode) {
        window.AndroidBridge.setOfflineTimeZoneMode(settings.offlineTzMode);
      }
      return jsonStr;
    }

    // Auto-save: every control change is persisted after a short debounce, so a
    // driver never loses a setting by closing the panel without pressing Save.
    var titanAutoSaveTimer = null;
    var titanLastAutoSaveToastMs = 0;
    var titanSuppressAutoSaveToastUntil = 0;
    function titanAutoSaveNow() {
      if (titanAutoSaveTimer) {
        clearTimeout(titanAutoSaveTimer);
      }
      titanAutoSaveTimer = null;
      persistSettings(collectSettings());
      const now = Date.now();
      const dict = I18N[state.lang] || I18N['en'];
      if (now > titanSuppressAutoSaveToastUntil && now - titanLastAutoSaveToastMs > 5000 && typeof showLauncherToast === 'function') {
        titanLastAutoSaveToastMs = now;
        showLauncherToast(dict['autosave_toast'] || '\u2713 Saved automatically', 1200);
      }
    }
    function titanScheduleAutoSave() {
      if (titanAutoSaveTimer) clearTimeout(titanAutoSaveTimer);
      titanAutoSaveTimer = setTimeout(titanAutoSaveNow, 600);
    }
    function initSettingsAutoSave() {
      if (typeof renderWeatherSettings === 'function') renderWeatherSettings();
      const modal = document.getElementById('settings-modal');
      if (!modal) return;
      modal.addEventListener('change', function () {
        titanScheduleAutoSave();
        /* noop */
      if (typeof titanUpdateExpanderSummaries === 'function') titanUpdateExpanderSummaries();
      }, true);
      modal.addEventListener('input', function () {
        titanScheduleAutoSave();
      }, true);
      modal.addEventListener('click', function (e) {
        const t = e.target;
        if (!t || !t.closest) return;
        if (t.closest('.settings-btn') || t.closest('.fuel-step-btn') || t.closest('.color-dot') ||
            t.closest('.accent-swatch') || t.closest('.bg-tint-dot') || t.closest('.switch')) {
          titanScheduleAutoSave();
        }
      }, true);
    }
    window.initSettingsAutoSave = initSettingsAutoSave;

    function updateLockPillUi(key, isChecked) {
      let pillId = '';
      if (key === 'speed_lock') pillId = 'pill-lock-speed';
      else if (key === 'walk_lock') pillId = 'pill-lock-walk';
      else if (key === 'off_unlock') pillId = 'pill-lock-off';

      const isAr = (typeof state !== 'undefined' && state.lang === 'ar');
      const pill = document.getElementById(pillId);
      if (pill) {
        if (isChecked) {
          pill.innerText = isAr ? '\u0645\u0641\u0639\u0644' : 'ON';
          pill.className = 'lock-pill-badge active-on';
        } else {
          pill.innerText = isAr ? '\u0645\u0639\u0637\u0644' : 'OFF';
          pill.className = 'lock-pill-badge';
        }
      }
    }

    let cachedCanConnected = false;
    function updateCanStatusBadge(isConnected) {
      cachedCanConnected = !!isConnected;
    }

    function applySavedSettingsJson(jsonStr) {
      if (!jsonStr) return;
      try {
        const s = typeof jsonStr === 'string' ? JSON.parse(jsonStr) : jsonStr;
        if (s.lang) setLanguage(s.lang);
        if (s.numFormat) {
          if (typeof setNumberFormat === 'function') setNumberFormat(s.numFormat);
        } else {
          try {
            var savedFmt = localStorage.getItem('shine_cockpit_num_format');
            if (savedFmt && typeof setNumberFormat === 'function') setNumberFormat(savedFmt);
          } catch(e) {}
        }
        if (s.defaultPage) setDefaultPageOption(s.defaultPage);
        if (s.carColor) setCarColor(s.carColor === '#ffffff' ? '#e2e8f0' : s.carColor);
        if (s.roofOption) setRoofOption(s.roofOption);
        if (s.lipOption) setLipOption(s.lipOption);
        if (s.seatOption) setSeatOption(s.seatOption);
        if (s.plateText) {
          state.plateText = s.plateText;
          const pInput = document.getElementById('plate-input');
          if (pInput) pInput.value = s.plateText;
          updateLicensePlateText(s.plateText);
        }
        if (s.speedLock !== undefined) {
          updateLockPillUi('speed_lock', !!s.speedLock);
          const elDl1 = document.getElementById('chk-dl-1');
          if (elDl1) elDl1.checked = !!s.speedLock;
        }
        if (s.walkLock !== undefined) {
          updateLockPillUi('walk_lock', !!s.walkLock);
          const elDl2 = document.getElementById('chk-dl-2');
          if (elDl2) elDl2.checked = !!s.walkLock;
        }
        if (s.offUnlock !== undefined) {
          updateLockPillUi('off_unlock', !!s.offUnlock);
          const elDl3 = document.getElementById('chk-dl-3');
          if (elDl3) elDl3.checked = !!s.offUnlock;
        }
        if (s.sc360) applySc360Settings(s.sc360);
        if (s.autoBoot !== undefined) {
          state.autoBoot = !!s.autoBoot;
          const chk = document.getElementById('chk-auto-boot');
          if (chk) chk.checked = !!s.autoBoot;
        }
        if (s.watchdogEnabled !== undefined) {
          const chkWd = document.getElementById('chk-watchdog');
          if (chkWd) chkWd.checked = !!s.watchdogEnabled;
        }
        if (s.offlineTimeGuard !== undefined) {
          state.offlineTimeGuard = !!s.offlineTimeGuard;
        }
        if (s.offlineTzMode !== undefined) {
          state.offlineTzMode = s.offlineTzMode;
        }
        updateOfflineTimeUi(state.offlineTimeGuard !== false, state.offlineTzMode || 'auto');
        applyFuelWarnSettings(s);
        applyTyreWarnSettings(s);
        applySpeedAlertSettings(s);
        if (s.modeSourceCycle !== undefined) {
          const chkMode = document.getElementById('chk-mode-source');
          if (chkMode) chkMode.checked = !!s.modeSourceCycle;
        }
        if (s.tripAAutoReset !== undefined) {
          state.tripAAutoReset = !!s.tripAAutoReset;
          const chkTripAuto = document.getElementById('chk-trip-a-auto-reset');
          if (chkTripAuto) chkTripAuto.checked = state.tripAAutoReset;
        }
        if (s.uiThemeMode) uiThemeMode = (s.uiThemeMode === 'light' || s.uiThemeMode === 'auto') ? s.uiThemeMode : 'dark';
        if (s.uiAccent) uiAccentId = normalizePaletteKey(s.uiAccent, 'electric_blue');
        if (s.bg3dMode) bg3dMode = (s.bg3dMode === 'light' || s.bg3dMode === 'auto') ? s.bg3dMode : 'dark';
        if (s.bg3dTint) bg3dTint = normalizePaletteKey(s.bg3dTint, 'teal');
        if (s.wpBgMode) wpBgMode = (s.wpBgMode === 'light' || s.wpBgMode === 'dark' || s.wpBgMode === 'auto' || s.wpBgMode === 'image') ? s.wpBgMode : 'same';
        if (s.wpBgTint) wpBgTint = normalizePaletteKey(s.wpBgTint, 'teal');
        applyUiTheme(false);
        applyBackdropTheme(false);
        if (s.widgetLayoutLocked !== undefined) {
          onWidgetLockChanged(!!s.widgetLayoutLocked);
        }
        refreshWidgetPagesUi();
        refreshVersionBadge();
      } catch(e) {
        console.error('[Settings] Error applying saved settings JSON:', e);
      }
    }
    window.applySavedSettingsJson = applySavedSettingsJson;

    function loadSavedSettings() {
      let jsonStr = '';
      if (window.AndroidBridge && window.AndroidBridge.getSettings) {
        try { jsonStr = window.AndroidBridge.getSettings(); } catch(e) {}
      }
      if (!jsonStr) {
        try { jsonStr = localStorage.getItem('shine_cockpit_settings') || ''; } catch(e) {}
      }
      if (jsonStr) {
        window.applySavedSettingsJson(jsonStr);
      } else {
        let initialLang = state.lang || 'en';
        try {
          const legacyLang = localStorage.getItem('shine_cockpit_lang');
          if (legacyLang) initialLang = legacyLang;
        } catch(e) {}
        setLanguage(initialLang);
        applyUiTheme(false);
        applyBackdropTheme(false);
      }
      if (!state.defaultPage) {
        try {
          const savedDefPage = localStorage.getItem('shine_default_page');
          if (savedDefPage) setDefaultPageOption(savedDefPage);
        } catch(e) {}
      }
      if (!window.__initialDefaultPageApplied) {
        window.__initialDefaultPageApplied = true;
      }
      if (window.AndroidBridge && typeof window.AndroidBridge.isWatchdogEnabled === 'function') {
        try {
          const wd = window.AndroidBridge.isWatchdogEnabled();
          const chkWd = document.getElementById('chk-watchdog');
          if (chkWd) chkWd.checked = wd;
        } catch(e) {}
      }
      window.pollNativeClockSync();

      // Send the Smart 360 tab values (saved or defaults) to the native
      // automation service once the page is ready. Silent: no auto-save toast.
      pushSmart360Settings(true);

      // Initialize persistent sunroof state (default to 'close')
      try {
        const savedSr = localStorage.getItem('shine_sunroof_user_state') || 'close';
        applySunroofVisualState(savedSr, false);
      } catch (e) {}
    }

    function toggleVehicleConfig(key, val) {
      // Original Shine Comfort Controls: ON=2 / OFF=1.
      if (key === 'speed_lock') sendCanCommand('AutomaticLocking', val ? 2 : 1);
      else if (key === 'walk_lock') sendCanCommand('WALK_LOCK_SWITCH', val ? 2 : 1);
      else if (key === 'off_unlock') sendCanCommand('ShutdownAutoUlockSwitch', val ? 2 : 1);
    }

    function sendCanCommand(command, data) {
      if (window.AndroidBridge && window.AndroidBridge.postCanCommand) {
        window.AndroidBridge.postCanCommand(command, JSON.stringify(data));
        return;
      }
      // Browser simulator: mirror the real lock-option commands so the
      // Smart Lock switches can be reviewed without the car connected.
      const simLocks = window.__simLocks;
      if (!simLocks) return;
      if (command === 'AutomaticLocking') {
        simLocks.speedLock = Number(data) === 2 ? 2 : 1;
      } else if (command === 'WALK_LOCK_SWITCH') {
        simLocks.walkLock = Number(data) === 2 ? 2 : 1;
      } else if (command === 'ShutdownAutoUlockSwitch') {
        simLocks.offUnlock = Number(data) === 2 ? 2 : 1;
      }
    }

    /* ========================================================
       CAN TELEMETRY & INTERACTIVE VERTICAL INDICATORS
       ======================================================== */
    let lastInstFuelUpdate = 0;
    let cachedInstFuel = 0.0;
    let lastRangeUpdate = 0;
    let cachedRange = 290;
    let cachedCurrentSpeed = 0;
    let cachedFuelRemain = 17.1;
    let cachedFuelPct = 31;
    let cachedAmbient = 24;
    let cachedAvgFuel = 6.5;
    let cachedCoolant = 90;

    function updateAmbientDisplay(temp) {
      cachedAmbient = temp;
      const aEl = document.getElementById('val-ambient');
      if (aEl) aEl.innerText = window.toLangDigits(temp);
    }

    function updateInstFuelDisplay() {
      const fInstEl = document.getElementById('val-inst-fuel');
      const uInstEl = document.getElementById('unit-inst-fuel');
      if (!fInstEl) return;
      const isAr = (state.lang === 'ar');
      if (cachedCurrentSpeed <= 0) {
        if (cachedInstFuel > 0.05 && cachedInstFuel <= 5.0) {
          fInstEl.innerText = window.toLangDigits(cachedInstFuel.toFixed(1));
          if (uInstEl) uInstEl.innerText = isAr ? '\u0644\u062A\u0631/\u0633' : 'L/h';
        } else {
          fInstEl.innerText = window.toLangDigits('0.0');
          if (uInstEl) uInstEl.innerText = isAr ? '\u0644\u062A\u0631 / \u0661\u0660\u0660' : 'L/100';
        }
      } else {
        fInstEl.innerText = window.toLangDigits(cachedInstFuel.toFixed(1));
        if (uInstEl) uInstEl.innerText = isAr ? '\u0644\u062A\u0631 / \u0661\u0660\u0660' : 'L/100';
      }
    }

    function updateRangeDisplay() {
      const rEl = document.getElementById('val-range');
      if (rEl) rEl.innerText = window.toLangDigits(cachedRange);
    }

    function calculateInstantRange() {
      let cons = cachedInstFuel;
      if (!cons || cons < 1.0) {
        cons = (typeof cachedAvgFuel !== 'undefined' && cachedAvgFuel > 2.0) ? cachedAvgFuel : 6.4;
      }
      const remain = (cachedFuelRemain && cachedFuelRemain > 0) ? cachedFuelRemain : ((cachedFuelPct / 100) * 50);
      const calculatedRange = Math.round((remain / cons) * 100);
      cachedRange = Math.max(10, Math.min(1200, calculatedRange));
      updateRangeDisplay();
    }

    function updateFuelRemainingDisplay() {
      const fpEl = document.getElementById('val-fuel-pct');
      if (fpEl) fpEl.innerText = (state.lang === 'ar') ? ('%' + window.toLangDigits(cachedFuelPct)) : (window.toLangDigits(cachedFuelPct) + '%');
      const flEl = document.getElementById('val-fuel-liters');
      if (flEl) flEl.innerText = window.toLangDigits(Number(cachedFuelRemain).toFixed(1));
    }

    function updateFuelDisplays() {
      updateInstFuelDisplay();
      calculateInstantRange();
      updateFuelRemainingDisplay();
    }
    setInterval(calculateInstantRange, 5000);

    window.onCanTelemetry = function(data) {
      if (data.canConnected !== undefined) {
        updateCanStatusBadge(data.canConnected);
      }

      if (data.locks) {
        if (data.locks.speedLock !== undefined && data.locks.speedLock >= 0) {
          updateLockPillUi('speed_lock', data.locks.speedLock === 2);
        }
        if (data.locks.walkLock !== undefined && data.locks.walkLock >= 0) {
          updateLockPillUi('walk_lock', data.locks.walkLock === 2);
        }
        if (data.locks.offUnlock !== undefined && data.locks.offUnlock >= 0) {
          updateLockPillUi('off_unlock', data.locks.offUnlock === 2);
        }
        syncDoorLockSwitches(data.locks);
      }

      if (data.speed !== undefined) {
        cachedCurrentSpeed = data.speed;
        updateSpeed(data.speed);
      }
      if (data.coolant !== undefined) {
        cachedCoolant = data.coolant;
      }
      if (data.ambient !== undefined) {
        updateAmbientDisplay(data.ambient);
      }

      if (data.instFuel !== undefined) {
        cachedInstFuel = data.instFuel;
        const now = Date.now();
        if (now - lastInstFuelUpdate >= 800 || lastInstFuelUpdate === 0) {
          lastInstFuelUpdate = now;
          updateInstFuelDisplay();
        }
      }

      if (data.avgFuel !== undefined) {
        cachedAvgFuel = data.avgFuel;
      }

      if (data.range !== undefined) {
        cachedRange = data.range;
        const now = Date.now();
        if (now - lastRangeUpdate >= 10000 || lastRangeUpdate === 0) {
          lastRangeUpdate = now;
          updateRangeDisplay();
        }
      }

      if (data.fuelPct !== undefined || data.fuelRemain !== undefined) {
        if (data.fuelPct !== undefined) cachedFuelPct = data.fuelPct;
        if (data.fuelRemain !== undefined) cachedFuelRemain = data.fuelRemain;
        updateFuelRemainingDisplay();
      }

      if (data.tpms) {
        state.tpmsSystemWarn = !!data.tpms.sysWarn;
        updateTpmsTire('fl', data.tpms.fl);
        updateTpmsTire('fr', data.tpms.fr);
        updateTpmsTire('rl', data.tpms.rl);
        updateTpmsTire('rr', data.tpms.rr);
      }

      let visual3DChanged = false;
      if (data.sunroof !== undefined) {
        const srVal = String(data.sunroof).toLowerCase();
        if (srVal === 'open' || srVal === 'tilt' || srVal === 'close') {
          if (Date.now() > manualSunroofCooldown) {
            const srPos = Number(data.sunroofPos || 0);
            // Preserve tilt until physical sunroof actually closes ('close') or slides open (sunroofPos > 0)
            if (state.sunroof === 'tilt' && srVal === 'open' && srPos <= 0) {
              // Keep tilted state
            } else if (state.sunroof !== srVal) {
              applySunroofVisualState(srVal);
              visual3DChanged = true;
            }
          }
        }
      }

      if (data.doors) {
        const nowDoor = Date.now();
        let newlyOpenedDoor = null;
        let anyDoorChanged = false;
        for (let k in data.doors) {
          const canVal = data.doors[k] ? 1 : 0;
          const prevCanVal = lastCanDoors[k];
          lastCanDoors[k] = canVal;
          if (prevCanVal !== null && prevCanVal !== undefined && canVal !== prevCanVal) {
            anyDoorChanged = true;
          }
          if (k === 'trunk') {
            // Trunk: show open if physical trunk is open, or sync closed when physical trunk closes or after manual open cooldown
            if (canVal === 1 || (prevCanVal === 1 && canVal === 0) || nowDoor > (manualDoorLockUntil.trunk || 0)) {
              state.targetDoors.trunk = canVal;
              const btn = document.getElementById('btn-side-trunk');
              if (btn) btn.classList.toggle('active', canVal > 0);
            }
          } else if (state.targetDoors[k] !== undefined) {
            state.targetDoors[k] = canVal;
          }

          // Detect transition to open state (from 0 or null to 1)
          if (canVal === 1 && prevCanVal !== 1) {
            newlyOpenedDoor = k;
          }
        }

        if (newlyOpenedDoor) {
          visual3DChanged = true;
          if (typeof snapCameraToDoor === 'function') snapCameraToDoor(newlyOpenedDoor);
        } else if (anyDoorChanged) {
          visual3DChanged = true;
          // A door or trunk state changed (e.g., closed); always return to hero 10 seconds after last change
          if (typeof resetAutoReturnTimer === 'function') resetAutoReturnTimer(10000);
        }
      }

      if (data.lights) {
        let lgtChanged = false;
        const afterManualCooldown = Date.now() > manualLightCooldown;
        const syncSteadyLight = (canKey, stateKey) => {
          if (data.lights[canKey] === undefined) return;
          const cur = !!data.lights[canKey];
          const prev = lastCanLights[canKey];
          lastCanLights[canKey] = cur;
          if ((prev !== cur) || afterManualCooldown) {
            if (state.lights[stateKey] !== cur) {
              state.lights[stateKey] = cur;
              lgtChanged = true;
            }
          }
        };
        syncSteadyLight('lowBeam', 'dipped');
        syncSteadyLight('highBeam', 'main');
        syncSteadyLight('fogFront', 'fog');
        syncSteadyLight('posLight', 'position');

        if (data.lights.hazard !== undefined) {
          const hz = !!data.lights.hazard;
          const prevHz = lastCanLights.hazard;
          lastCanLights.hazard = hz;
          if ((prevHz !== hz) || afterManualCooldown) {
            if (state.flashers.hazard !== hz) {
              state.flashers.hazard = hz;
              lgtChanged = true;
            }
          }
        }
        // Left & Right Turn Signals: synced with physical stalk (0x92-0x10 / LightStatus) and screen controls
        if (data.lights.dirL !== undefined) {
          const dl = !!data.lights.dirL;
          const prevDl = lastCanLights.dirL;
          lastCanLights.dirL = dl;
          if (prevDl !== dl) {
            state.flashers.left = dl;
            if (dl) {
              state.flashers.right = false;
              state.flashers.hazard = false;
              flasherPhase = true;
              flasherTimer = 0;
            }
            lgtChanged = true;
          }
        }
        if (data.lights.dirR !== undefined) {
          const dr = !!data.lights.dirR;
          const prevDr = lastCanLights.dirR;
          lastCanLights.dirR = dr;
          if (prevDr !== dr) {
            state.flashers.right = dr;
            if (dr) {
              state.flashers.left = false;
              state.flashers.hazard = false;
              flasherPhase = true;
              flasherTimer = 0;
            }
            lgtChanged = true;
          }
        }
        if (lgtChanged) {
          visual3DChanged = true;
          updateLightBarVisuals();
          if (typeof updateLights === 'function') updateLights();
        }
      }

      if (data.gear !== undefined && state.gear !== data.gear) { state.gear = data.gear; visual3DChanged = true; }
      if (data.swcAngle !== undefined && Math.abs((state.swcAngle || 0) - data.swcAngle) >= 1) { state.swcAngle = data.swcAngle; visual3DChanged = true; }
      if (data.swcDirection !== undefined && state.swcDirection !== data.swcDirection) { state.swcDirection = data.swcDirection; visual3DChanged = true; }
      if ((data.speed || 0) > 0.5) { visual3DChanged = true; }

      if (!window.isCar3DFrozen && visual3DChanged) {
        idleRenderCountdown = 32;
        requestRender();
      }
    };

    function updateSpeed(s) {
      state.telemetry.speed = s;
    }

    // Telemetry Smooth 0.5s Simulation Loop (browser demo only — zero timer on Android head unit)
    if (!window.AndroidBridge) {
      window.__simLocks = window.__simLocks || { speedLock: 2, walkLock: 1, offUnlock: 1 };
      setInterval(() => {
        const time = Date.now() / 2500;
        const simSpeed = Math.round(68 + Math.sin(time) * 18);
        const simInst = Math.round((6.1 + Math.sin(Date.now() / 3000) * 1.4) * 10) / 10;
        window.onCanTelemetry({
          speed: simSpeed,
          coolant: 90,
          ambient: 24,
          instFuel: simInst,
          avgFuel: 6.5,
          range: 290,
          fuelRemain: 17.1,
          fuelCapacity: 55,
          fuelPct: 31,
          locks: window.__simLocks
        });
      }, 500);
    }

    // --- Top Statusbar Connectivity Engine (Bluetooth, Wi-Fi, Cellular) ---
    window.connectivityState = {
      bluetooth: true,
      wifi: true,
      cellular: true
    };

    window.setConnectivityStatus = function(type, isConnected) {
      if (window.connectivityState.hasOwnProperty(type)) {
        window.connectivityState[type] = !!isConnected;
        const el = document.getElementById('sb-indicator-' + type);
        if (el) {
          if (isConnected) {
            el.classList.remove('disconnected');
            el.classList.add('connected');
            el.setAttribute('title', type.toUpperCase() + ': Connected (Online)');
          } else {
            el.classList.remove('connected');
            el.classList.add('disconnected');
            el.setAttribute('title', type.toUpperCase() + ': Disconnected (Offline)');
          }
        }
        if (typeof window.updateConnectivityModalUI === 'function') {
          window.updateConnectivityModalUI(type);
        }
      }
    };

    window.updateConnectivityModalUI = function(type) {
      const types = type ? [type] : ['cellular', 'bluetooth', 'wifi'];
      types.forEach(function(t) {
        const isConnected = !!window.connectivityState[t];
        const btn = document.getElementById('conn-btn-' + t) || document.getElementById('conn-tile-' + t);
        if (btn) {
          if (isConnected) {
            btn.classList.remove('disconnected');
            btn.classList.add('connected');
          } else {
            btn.classList.remove('connected');
            btn.classList.add('disconnected');
          }
        }
      });
    };

    window.openConnectivityModal = function(initialFocus) {
      const modal = document.getElementById('connectivity-modal');
      const box = document.getElementById('connectivity-modal-box');
      if (!modal || !box) return;

      // Pause 3D Car Rendering during modal display to prevent lag/stutter
      if (typeof window.setCar3DFrozen === 'function') {
        window.setCar3DFrozen(true);
      }

      window.updateConnectivityModalUI();
      box.classList.remove('twist-out');
      box.classList.add('twist-in');
      modal.classList.add('active');
      // Honor the requested initial focus (status-bar indicator tap) and move
      // the matching connectivity tile into view. This must run after the
      // modal becomes active (visible); focusing a hidden tile is ignored.
      if (initialFocus) {
        const tile = document.getElementById('conn-btn-' + initialFocus) || document.getElementById('conn-tile-' + initialFocus);
        if (tile) {
          try { tile.focus(); } catch (e) {}
          if (typeof tile.scrollIntoView === 'function') {
            try { tile.scrollIntoView({ block: 'center' }); } catch (e2) {}
          }
        }
      }
    };

    window.closeConnectivityModal = function(event) {
      if (event && event.stopPropagation) {
        event.stopPropagation();
      }
      const modal = document.getElementById('connectivity-modal');
      const box = document.getElementById('connectivity-modal-box');
      if (!modal || !box) return;

      box.classList.remove('twist-in');
      box.classList.add('twist-out');

      setTimeout(function() {
        modal.classList.remove('active');
        box.classList.remove('twist-out');
        // Resume 3D Car Rendering smoothly
        if (typeof window.setCar3DFrozen === 'function') {
          window.setCar3DFrozen(false);
        }
      }, 230);
    };

    // Single Tap Toggle
    window.toggleConnectivity = function(type) {
      if (window.connectivityState.hasOwnProperty(type)) {
        const newState = !window.connectivityState[type];
        window.setConnectivityStatus(type, newState);

        // Hardware toggle calls
        if (window.AndroidBridge) {
          if (type === 'wifi' && typeof window.AndroidBridge.setWifiEnabled === 'function') {
            window.AndroidBridge.setWifiEnabled(newState);
          } else if (type === 'bluetooth' && typeof window.AndroidBridge.setBluetoothEnabled === 'function') {
            window.AndroidBridge.setBluetoothEnabled(newState);
          }
        }

        // Haptic feedback
        if (window.navigator && window.navigator.vibrate) {
          window.navigator.vibrate(35);
        }
      }
    };

    window.toggleStatusIndicator = function(type) {
      window.openConnectivityModal(type);
    };

    // Long Press Progressive Glow Handling (Hold for 650ms -> Opens Android Native Settings)
    window._connHoldTimers = {};
    window._connLongPressFired = {};

    window.handleConnTilePointerDown = function(type, ev) {
      window._connLongPressFired[type] = false;
      const btn = document.getElementById('conn-btn-' + type) || document.getElementById('conn-tile-' + type);
      if (btn) btn.classList.add('charging');

      clearTimeout(window._connHoldTimers[type]);
      window._connHoldTimers[type] = setTimeout(function() {
        window._connLongPressFired[type] = true;
        if (btn) btn.classList.remove('charging');

        // Haptic feedback pulse on firing
        if (window.navigator && window.navigator.vibrate) {
          window.navigator.vibrate([40, 70, 40]);
        }

        // Open Android Native Settings
        if (window.AndroidBridge && typeof window.AndroidBridge.openConnectivitySettings === 'function') {
          window.AndroidBridge.openConnectivitySettings(type);
        } else {
          console.log('[Connectivity] Long-press fired: Open ' + type + ' native settings');
        }

        // Auto close modal smoothly after opening settings
        setTimeout(window.closeConnectivityModal, 220);
      }, 650);
    };

    window.handleConnTilePointerUp = function(type, ev) {
      const btn = document.getElementById('conn-btn-' + type) || document.getElementById('conn-tile-' + type);
      if (btn) btn.classList.remove('charging');
      clearTimeout(window._connHoldTimers[type]);

      if (!window._connLongPressFired[type]) {
        // Quick single tap: toggle hardware state
        window.toggleConnectivity(type);
      }
      window._connLongPressFired[type] = false;
    };

    window.handleConnTilePointerCancel = function(type, ev) {
      const btn = document.getElementById('conn-btn-' + type) || document.getElementById('conn-tile-' + type);
      if (btn) btn.classList.remove('charging');
      clearTimeout(window._connHoldTimers[type]);
      window._connLongPressFired[type] = false;
    };

    window.__onNativeConnectivityPush = function(data) {
      if (!data) return;
      try {
        const parsed = (typeof data === 'string') ? JSON.parse(data) : data;
        if (parsed && typeof parsed === 'object') {
          if (parsed.hasOwnProperty('bluetooth')) window.setConnectivityStatus('bluetooth', parsed.bluetooth);
          if (parsed.hasOwnProperty('wifi')) window.setConnectivityStatus('wifi', parsed.wifi);
          if (parsed.hasOwnProperty('cellular')) window.setConnectivityStatus('cellular', parsed.cellular);
        }
      } catch (e) {}
    };

    window.syncConnectivityFromAndroid = function() {
      if (window.AndroidBridge && typeof window.AndroidBridge.getConnectivityStatusJson === 'function') {
        try {
          const raw = window.AndroidBridge.getConnectivityStatusJson();
          if (raw) {
            const data = JSON.parse(raw);
            if (data.hasOwnProperty('bluetooth')) window.setConnectivityStatus('bluetooth', data.bluetooth);
            if (data.hasOwnProperty('wifi')) window.setConnectivityStatus('wifi', data.wifi);
            if (data.hasOwnProperty('cellular')) window.setConnectivityStatus('cellular', data.cellular);
          }
        } catch(e) {
          console.warn('[Statusbar] sync error:', e);
        }
      }
    };

    setTimeout(window.syncConnectivityFromAndroid, 1200);
    if (!window.AndroidBridge) {
      setInterval(window.syncConnectivityFromAndroid, 10000);
    }
    setInterval(window.pollNativeClockSync, 15000);

    /* ========================================================
       DIAGNOSTICS / ERROR REPORTS
       ======================================================== */
    const DIAG_TEXTS = {
      ar: {
        'lbl-diag-sec': 'الدعم وتقارير الأخطاء',
        'lbl-diag-title': 'الإبلاغ عن مشكلة',
        'desc-diag-title': 'يتم إرسال تقرير فني (إصدار التطبيق، حالة الجهاز، سجل أحداث اللانشر، حالة الخيوط، ولقطة شاشة اختيارية) إلى المطور عبر البريد الإلكتروني.',
        'notePlaceholder': 'اكتب وصف المشكلة هنا...',
        'btn-diag-send': 'إرسال بلاغ',
        'btn-diag-privacy': 'الخصوصية',
        'lbl-diag-auto': 'تقارير التجميد والانهيار التلقائية',
        'desc-diag-auto': 'إرسال تقرير فني تلقائياً إذا تجمّدت الواجهة أو توقف التطبيق بشكل مفاجئ.',
        'lbl-diag-shots': 'إرفاق لقطة شاشة تلقائياً',
        'desc-diag-shots': 'التقاط صورة للشاشة لحظة التجميد لمساعدتنا في التشخيص؛ قد تُظهر ما هو معروض حالياً على الشاشة.',
        'm-diag-review-title': 'مراجعة وإرسال بلاغ مشكلة',
        'lbl-diag-review-note': 'وصف المشكلة',
        'lbl-diag-review-data': 'البيانات التي سيتم إرسالها',
        'lbl-diag-consent': 'أوافق على إرفاق لقطة الشاشة الموضحة أعلاه مع هذا التقرير (اختياري).',
        'consentOk': 'سيتم إرسال لقطة الشاشة الموضحة أعلاه مع التقرير.',
        'btn-diag-review-cancel': 'إلغاء',
        'btn-diag-review-send': 'إرسال التقرير',
        'm-diag-notice-title': 'تشخيص أعطال Titan',
        'btn-diag-notice-keep': 'موافق، إبقاء التفعيل',
        'btn-diag-notice-off': 'إيقاف',
        'm-privacy-title': 'سياسة الخصوصية',
        'btn-privacy-close': 'إغلاق',
        'noticeText': 'يمكن لتطبيق Titan Launcher إرسال تقرير فني مختصر تلقائياً إذا تجمّدت الواجهة أو حدث توقف مفاجئ، لمساعدتنا على اكتشاف الأعطال وإصلاحها بسرعة. يمكنك إيقاف هذه الميزة في أي وقت من الإعدادات.',
        'privacyHtml': '<p><b>لماذا نجمع هذه البيانات؟</b> يحتفظ اللانشر بسجل فني مختصر لأحداث التشغيل (تبديل مصادر الصوت، توجيه الصوت، ضبط الراديو) لتشخيص أسباب التجميد والأعطال وإصلاحها.</p><p><b>ما البيانات التي يتم جمعها؟</b> إصدار التطبيق، طراز الشاشة وإصدار أندرويد، حالة الذاكرة والتخزين والشبكة، مصدر الصوت الحالي، آخر أحداث اللانشر، سجل الخيوط والأعطال المنقّى، ولقطة شاشة عند التجميد (إن كانت مفعّلة).</p><p><b>تنقية الخصوصية:</b> يتم حذف مسارات الملفات، عناوين MAC وIP، البريد الإلكتروني، وبيانات الوسائط والشبكات تلقائياً من السجلات قبل الإرسال. لا نجمع أبداً جهات الاتصال أو الرسائل أو الموقع الجغرافي أو رقم الشاسيه (VIN) أو أي كلمات مرور.</p><p><b>الموافقة على لقطات الشاشة:</b> في البلاغات اليدوية تظهر لك لقطة الشاشة أولاً ولا يتم إرفاقها إلا إذا قمت بتفعيل خيار الموافقة، ويمكنك إرسال البلاغ بدون صورة. وفي التقارير التلقائية يمكنك إيقاف لقطات الشاشة أو التقارير بالكامل من الإعدادات في أي وقت.</p><p><b>مدة الاحتفاظ:</b> تُحفظ التقارير لدى المطور لمدة أقصاها 90 يوماً لغرض التشخيص ثم تُحذف.</p><p><b>للتواصل:</b> <span class="diag-ltr">saedmagdysms@gmail.com</span></p><p>آخر تحديث: <span class="diag-ltr">2026-12-01</span></p>',
        'status_idle': 'جاهز',
        'status_preparing': 'جاري تجهيز المعاينة...',
        'status_sending': 'جاري الإرسال...',
        'status_sent': 'تم الإرسال بنجاح',
        'status_queued': 'تم الحفظ وسيُرسل عند توفر الإنترنت',
        'status_error': 'تعذّر إرسال التقرير',
        'status_not_configured': 'خدمة التقارير غير مفعّلة في هذه النسخة',
        'send_toast': 'جاري إرسال التقرير...',
        'sent_toast': '✓ تم إرسال التقرير بنجاح',
        'error_toast': 'تعذّر إرسال التقرير، حاول لاحقاً',
        'queued_toast': 'تم حفظ التقرير وسيُرسل تلقائياً عند الاتصال بالإنترنت',
        'not_configured_toast': 'خدمة التقارير غير مفعّلة في هذه النسخة',
        'descSummary': 'ملخص البيانات الفنية',
        'no_note': '(لا توجد ملاحظة)',
        'screenshot_alt': 'لقطة شاشة',
        'auto_on_toast': 'تم تفعيل التقارير التلقائية',
        'auto_off_toast': 'تم إيقاف التقارير التلقائية',
        'shots_on_toast': 'تم تفعيل لقطات الشاشة التلقائية',
        'shots_off_toast': 'تم إيقاف لقطات الشاشة التلقائية',
        'eventsCount': 'الأحداث المسجّلة',
        'reportSize': 'حجم التقرير'
      },
      en: {
        'lbl-diag-sec': 'Support & Error Reports',
        'lbl-diag-title': 'Report a problem',
        'desc-diag-title': 'A technical report (app version, device state, launcher events, thread dump and an optional screenshot) will be sent to the developer by email.',
        'notePlaceholder': 'Type your problem description here...',
        'btn-diag-send': 'Send Report',
        'btn-diag-privacy': 'Privacy',
        'lbl-diag-auto': 'Automatic freeze & crash reports',
        'desc-diag-auto': 'Send a technical report automatically when the launcher freezes or crashes.',
        'lbl-diag-shots': 'Attach a screenshot automatically',
        'desc-diag-shots': 'Captures the screen at the moment of a freeze; it may show what is currently visible on screen.',
        'm-diag-review-title': 'Review & Send Problem Report',
        'lbl-diag-review-note': 'Your description',
        'lbl-diag-review-data': 'What will be sent',
        'lbl-diag-consent': 'Include the screenshot shown above with this report (optional).',
        'consentOk': 'The screenshot shown above will be attached to this report.',
        'btn-diag-review-cancel': 'Cancel',
        'btn-diag-review-send': 'Send Report',
        'm-diag-notice-title': 'Titan Diagnostics',
        'btn-diag-notice-keep': 'OK, keep enabled',
        'btn-diag-notice-off': 'Turn off',
        'm-privacy-title': 'Privacy Policy',
        'btn-privacy-close': 'Close',
        'noticeText': 'Titan Launcher can automatically send a short technical diagnostic report if the interface freezes or the app crashes, helping us find and fix issues faster. You can turn this off at any time from Settings.',
        'privacyHtml': '<p><b>Why we collect data:</b> the launcher keeps a short technical event log (source switches, audio routing, radio tuning) so we can diagnose freezes and crashes.</p><p><b>What is collected:</b> app version, device model and Android version, memory/storage/network state, current audio source, recent launcher events, sanitized thread dumps/logs, and (when enabled) a screen capture.</p><p><b>Privacy scrubbing:</b> file paths, MAC/IP addresses, email addresses, and media/network metadata fields are automatically redacted from logs before upload. We never collect contacts, messages, location, VIN/IMEI, or passwords.</p><p><b>Consent:</b> for manual reports, you preview the screenshot first and it is only attached if you tick the optional checkbox—you can still send the report without a screenshot. Automatic reports and screenshots can be turned off anytime in Settings.</p><p><b>Retention:</b> reports are kept by the developer for up to 90 days for troubleshooting, then deleted.</p><p><b>Contact:</b> <span class="diag-ltr">saedmagdysms@gmail.com</span></p><p>Last updated: <span class="diag-ltr">2026-12-01</span>.</p>',
        'status_idle': 'Idle',
        'status_preparing': 'Preparing preview...',
        'status_sending': 'Sending...',
        'status_sent': 'Sent',
        'status_queued': 'Queued for delivery',
        'status_error': 'Delivery failed',
        'status_not_configured': 'Diagnostics endpoint not configured in this build',
        'send_toast': 'Sending report...',
        'sent_toast': '✓ Report sent',
        'error_toast': 'Report delivery failed',
        'queued_toast': 'Report saved and will send when online',
        'not_configured_toast': 'Diagnostics endpoint not configured in this build',
        'descSummary': 'Technical data summary',
        'no_note': '(No description)',
        'screenshot_alt': 'Screenshot',
        'auto_on_toast': 'Automatic reports enabled',
        'auto_off_toast': 'Automatic reports disabled',
        'shots_on_toast': 'Automatic screenshots enabled',
        'shots_off_toast': 'Automatic screenshots disabled',
        'eventsCount': 'Events captured',
        'reportSize': 'Report size'
      },
      ru: {
        'lbl-diag-sec': 'Поддержка и отчёты об ошибках',
        'lbl-diag-title': 'Сообщить о проблеме',
        'desc-diag-title': 'Технический отчёт (версия приложения, состояние устройства, события лаунчера, дамп потоков и при желании скриншот) будет отправлен разработчику по почте.',
        'notePlaceholder': 'Опишите проблему здесь...',
        'btn-diag-send': 'Отправить отчёт',
        'btn-diag-privacy': 'Конфиденциальность',
        'lbl-diag-auto': 'Автоотчёты о зависаниях и сбоях',
        'desc-diag-auto': 'Автоматически отправлять технический отчёт при зависании интерфейса или сбое приложения.',
        'lbl-diag-shots': 'Автоматически прикреплять скриншот',
        'desc-diag-shots': 'Снимок экрана в момент зависания; на нём может быть видно то, что отображалось на экране.',
        'm-diag-review-title': 'Проверка и отправка отчёта',
        'lbl-diag-review-note': 'Ваше описание',
        'lbl-diag-review-data': 'Что будет отправлено',
        'lbl-diag-consent': 'Прикрепить показанный выше скриншот к этому отчёту (необязательно).',
        'consentOk': 'Показанный выше скриншот будет прикреплён к отчёту.',
        'btn-diag-review-cancel': 'Отмена',
        'btn-diag-review-send': 'Отправить',
        'm-diag-notice-title': 'Диагностика Titan',
        'btn-diag-notice-keep': 'ОК, оставить включённым',
        'btn-diag-notice-off': 'Выключить',
        'm-privacy-title': 'Политика конфиденциальности',
        'btn-privacy-close': 'Закрыть',
        'noticeText': 'Titan Launcher может автоматически отправлять краткий технический отчёт при зависании интерфейса или сбое, чтобы быстрее находить и исправлять ошибки. Вы можете отключить это в любой момент в Настройках.',
        'privacyHtml': '<p><b>Зачем собираются данные:</b> лаунчер ведёт краткий технический журнал событий (переключение источников звука, маршрутизация аудио, настройка радио) для диагностики зависаний и сбоев.</p><p><b>Что собирается:</b> версия приложения, модель устройства и версия Android, состояние памяти/хранилища/сети, текущий источник звука, последние события лаунчера, очищенные логи и дампы потоков, а также скриншот (если разрешено).</p><p><b>Очистка личных данных:</b> пути к файлам, MAC/IP-адреса, адреса электронной почты и метаданные медиа/сетей автоматически удаляются из логов до отправки. Контакты, сообщения, геолокация, VIN/IMEI и пароли никогда не собираются.</p><p><b>Согласие:</b> при ручной отправке вы сначала видите скриншот — он прикрепляется только при установленной галочке, а отчёт можно отправить и без него. Автоотчёты и скриншоты можно отключить в Настройках.</p><p><b>Хранение:</b> отчёты хранятся у разработчика до 90 дней для устранения ошибок, затем удаляются.</p><p><b>Контакт:</b> <span class="diag-ltr">saedmagdysms@gmail.com</span></p><p>Обновлено: <span class="diag-ltr">2026-12-01</span>.</p>',
        'status_idle': 'Готово',
        'status_preparing': 'Подготовка предпросмотра...',
        'status_sending': 'Отправка...',
        'status_sent': 'Отправлено',
        'status_queued': 'Сохранено в очередь отправки',
        'status_error': 'Ошибка отправки',
        'status_not_configured': 'Сервер отчётов не настроен в этой сборке',
        'send_toast': 'Отправка отчёта...',
        'sent_toast': '✓ Отчёт отправлен',
        'error_toast': 'Не удалось отправить отчёт',
        'queued_toast': 'Отчёт сохранён и будет отправлен при появлении сети',
        'not_configured_toast': 'Сервер отчётов не настроен в этой сборке',
        'descSummary': 'Сводка технических данных',
        'no_note': '(Без описания)',
        'screenshot_alt': 'Снимок экрана',
        'auto_on_toast': 'Автоотчёты включены',
        'auto_off_toast': 'Автоотчёты выключены',
        'shots_on_toast': 'Автоскриншоты включены',
        'shots_off_toast': 'Автоскриншоты выключены',
        'eventsCount': 'Записано событий',
        'reportSize': 'Размер отчёта'
      }
    };

    function diagTxt(key) {
      var dict = (state.lang && DIAG_TEXTS[state.lang]) ? DIAG_TEXTS[state.lang] : DIAG_TEXTS.en;
      if (dict && dict[key] !== undefined && dict[key] !== null) return String(dict[key]);
      if (DIAG_TEXTS.en[key] !== undefined && DIAG_TEXTS.en[key] !== null) return String(DIAG_TEXTS.en[key]);
      return key;
    }

    var diagInfo = null;
    var diagStatusMap = {};
    var diagPreviewNote = '';
    var diagPreviewLoading = false;
    var diagHasShot = false;
    var diagLastPreview = null;
    var diagLastSentToastAt = 0;

    function diagLoadInfo() {
      if (!(window.AndroidBridge && typeof window.AndroidBridge.getDiagnosticsInfo === 'function')) return null;
      try {
        var raw = window.AndroidBridge.getDiagnosticsInfo();
        var info = typeof raw === 'string' ? JSON.parse(raw) : (raw || {});
        diagInfo = info;
        return info;
      } catch (e) { return null; }
    }

    function updateDiagnosticsStatusText() {
      var status = 'idle';
      if (diagInfo && diagInfo.state) {
        status = String(diagInfo.state).split('|')[0] || 'idle';
      }
      if (status === 'none' || status === 'unavailable') status = 'idle';
      var text = diagTxt('status_' + status);
      var statusEl = document.getElementById('diag-status');
      if (statusEl) statusEl.innerText = text;
      var reviewStatusEl = document.getElementById('diag-review-status');
      if (reviewStatusEl && !diagPreviewLoading) {
        if (window.__diagConsentOk) reviewStatusEl.innerText = diagTxt('consentOk');
        else if (status === 'idle') reviewStatusEl.innerText = '';
        else reviewStatusEl.innerText = text;
      }
    }

    function refreshDiagnosticsLanguage() {
      try {
        var ids = [
          'lbl-diag-sec', 'lbl-diag-title', 'desc-diag-title',
          'btn-diag-send', 'btn-diag-privacy',
          'lbl-diag-auto', 'desc-diag-auto',
          'lbl-diag-shots', 'desc-diag-shots',
          'm-diag-review-title', 'lbl-diag-review-note', 'lbl-diag-review-data',
          'lbl-diag-consent', 'btn-diag-review-cancel', 'btn-diag-review-send',
          'm-diag-notice-title', 'btn-diag-notice-keep', 'btn-diag-notice-off',
          'm-privacy-title', 'btn-privacy-close'
        ];
        for (var i = 0; i < ids.length; i++) {
          var el = document.getElementById(ids[i]);
          if (el) {
            var span = el.querySelector('.sr-btn-text');
            if (span) span.innerText = diagTxt(ids[i]);
            else el.innerText = diagTxt(ids[i]);
          }
        }
        var noteEl = document.getElementById('diag-note');
        if (noteEl) noteEl.placeholder = diagTxt('notePlaceholder');
        var privacyEl = document.getElementById('privacy-content');
        if (privacyEl) privacyEl.innerHTML = diagTxt('privacyHtml');
        var noticeEl = document.getElementById('diag-notice-text');
        if (noticeEl) noticeEl.innerText = diagTxt('noticeText');
      } catch (e) {}
      if (typeof updateDiagnosticsStatusText === 'function') updateDiagnosticsStatusText();
      if (typeof window.refreshShineWaveLanguage === 'function') window.refreshShineWaveLanguage();
    }
    window.refreshDiagnosticsLanguage = refreshDiagnosticsLanguage;

    function diagSetToggles(info) {
      var autoVal = (info && info.autoReports !== undefined) ? !!info.autoReports : true;
      var shotsVal = (info && info.autoScreenshots !== undefined) ? !!info.autoScreenshots : true;
      var autoEl = document.getElementById('chk-diag-auto');
      var shotsEl = document.getElementById('chk-diag-shots');
      if (autoEl) autoEl.checked = autoVal;
      if (shotsEl) shotsEl.checked = shotsVal;
      diagInfo = info || diagInfo;
    }

    function initDiagnosticsUi() {
      refreshDiagnosticsLanguage();
      if (!(window.AndroidBridge && typeof window.AndroidBridge.getDiagnosticsInfo === 'function')) return;
      try { diagLoadInfo(); } catch (e) {}
      diagSetToggles(diagInfo);
      updateDiagnosticsStatusText();
      setTimeout(function () { maybeShowDiagnosticsNotice(); }, 2500);
    }

    function maybeShowDiagnosticsNotice() {
      if (!window.AndroidBridge || typeof window.AndroidBridge.getDiagnosticsInfo !== 'function') return;
      var info = diagLoadInfo();
      if (!info || info.noticeSeen) return;
      diagSetToggles(info);
      refreshDiagnosticsLanguage();
      var modal = document.getElementById('diag-notice-modal');
      if (modal) modal.style.display = 'flex';
    }

    function closeDiagnosticsNotice(keepChoice, ev) {
      if (ev && ev.stopPropagation) ev.stopPropagation();
      var modal = document.getElementById('diag-notice-modal');
      if (modal) modal.style.display = 'none';
      var chk = document.getElementById('chk-diag-auto');
      var keep;
      if (keepChoice === true) keep = true;
      else if (keepChoice === false) keep = false;
      else if (chk) keep = !!chk.checked;
      else keep = (diagInfo && diagInfo.autoReports !== undefined) ? !!diagInfo.autoReports : true;

      if (window.AndroidBridge && typeof window.AndroidBridge.setDiagnosticsAutoReports === 'function') {
        window.AndroidBridge.setDiagnosticsAutoReports(keep);
      }
      if (window.AndroidBridge && typeof window.AndroidBridge.markDiagnosticsNoticeSeen === 'function') {
        window.AndroidBridge.markDiagnosticsNoticeSeen();
      }
      if (chk) chk.checked = keep;
      showLauncherToast(keep ? diagTxt('auto_on_toast') : diagTxt('auto_off_toast'), 2800);
    }

    function renderDiagnosticReviewDynamic() {
      var noteTextEl = document.getElementById('diag-review-note-text');
      if (noteTextEl) noteTextEl.innerText = diagPreviewNote || diagTxt('no_note');
      var shot = document.getElementById('diag-review-shot');
      if (shot) shot.alt = diagTxt('screenshot_alt');
      var shotWrap = document.getElementById('diag-review-shot-wrap');
      if (shotWrap) shotWrap.style.display = diagHasShot ? 'block' : shotWrap.style.display;
    }

    function renderDiagnosticsPreview(preview) {
      diagPreviewLoading = false;
      diagLastPreview = preview || { ok: false };
      var btn = document.getElementById('btn-diag-review-send');
      var statusEl = document.getElementById('diag-review-status');
      var shot = document.getElementById('diag-review-shot');
      var wrap = document.getElementById('diag-review-shot-wrap');
      var consentRow = document.getElementById('diag-consent-row');
      var dataEl = document.getElementById('diag-review-data');

      if (!preview || preview.ok === false) {
        diagHasShot = false;
        if (wrap) wrap.style.display = 'none';
        if (consentRow) consentRow.style.display = 'none';
        if (statusEl) statusEl.innerText = diagTxt('status_error');
        if (btn) btn.disabled = false;
        renderDiagnosticReviewDynamic();
        return;
      }

      diagHasShot = !!(preview.shotPresent && preview.screenshot);
      if (shot) {
        if (diagHasShot) {
          shot.src = preview.screenshot;
          if (wrap) wrap.style.display = 'block';
          if (consentRow) consentRow.style.display = 'flex';
        } else {
          shot.src = '';
          if (wrap) wrap.style.display = 'none';
          if (consentRow) consentRow.style.display = 'none';
        }
      }

      var info = diagInfo || diagLoadInfo() || {};
      var lines = [];
      lines.push(diagTxt('descSummary') + ':');
      lines.push('v' + (info.versionName || '2.2.1') + ' (' + (info.versionCode !== undefined ? info.versionCode : 15) + ')');
      if (info.deviceModel) lines.push(info.deviceModel);
      if (preview.state) lines.push(preview.state);
      lines.push(diagTxt('eventsCount') + ': ' + (preview.events || 0));
      var totalBytes = (preview.sizeBytes || 0) + (diagHasShot ? (preview.shotBytes || 0) : 0);
      if (totalBytes > 0) {
        lines.push(diagTxt('reportSize') + ': ~' + Math.max(1, Math.round(totalBytes / 1024)) + ' KB');
      }
      if (dataEl) dataEl.innerText = lines.join('\n');
      if (statusEl) statusEl.innerText = '';
      if (btn) btn.disabled = false;
      renderDiagnosticReviewDynamic();
      updateDiagnosticsSendState();
    }

    window.onDiagnosticsPreview = function (previewObj) {
      var preview = previewObj;
      try {
        if (typeof previewObj === 'string') preview = JSON.parse(previewObj);
      } catch (e) { preview = null; }
      renderDiagnosticsPreview(preview);
    };

    function openDiagnosticsReview(e) {
      if (e && e.stopPropagation) e.stopPropagation();
      var modal = document.getElementById('diag-review-modal');
      var noteEl = document.getElementById('diag-note');
      var note = noteEl ? (noteEl.value || '').trim() : '';
      diagPreviewNote = note;

      var noteTextEl = document.getElementById('diag-review-note-text');
      if (noteTextEl) noteTextEl.innerText = note || diagTxt('no_note');

      var chk = document.getElementById('chk-diag-consent');
      if (chk) chk.checked = false;
      var consentRowEl = document.getElementById('diag-consent-row');
      if (consentRowEl) consentRowEl.classList.remove('is-checked');
      window.__diagConsentOk = false;
      diagHasShot = false;

      var wrap = document.getElementById('diag-review-shot-wrap');
      if (wrap) wrap.style.display = 'none';
      var consentRow = document.getElementById('diag-consent-row');
      if (consentRow) consentRow.style.display = 'none';
      var dataEl = document.getElementById('diag-review-data');
      if (dataEl) dataEl.innerText = '';
      var statusEl = document.getElementById('diag-review-status');
      if (statusEl) statusEl.innerText = diagTxt('status_preparing');
      var btn = document.getElementById('btn-diag-review-send');
      if (btn) btn.disabled = true;

      if (modal) modal.style.display = 'flex';
      diagPreviewLoading = true;

      if (window.AndroidBridge && typeof window.AndroidBridge.requestDiagnosticsPreview === 'function') {
        window.AndroidBridge.requestDiagnosticsPreview(note);
      } else if (window.AndroidBridge && typeof window.AndroidBridge.previewDiagnosticsReport === 'function') {
        setTimeout(function () {
          var preview = null;
          try { preview = JSON.parse(window.AndroidBridge.previewDiagnosticsReport(note)); } catch (e2) { preview = null; }
          renderDiagnosticsPreview(preview);
        }, 30);
      } else {
        diagPreviewLoading = false;
        if (statusEl) statusEl.innerText = diagTxt('status_error');
        if (btn) btn.disabled = true;
      }
    }

    function updateDiagnosticsSendState() {
      var chk = document.getElementById('chk-diag-consent');
      var ok = !!(chk && chk.checked);
      window.__diagConsentOk = ok;
      var row = document.getElementById('diag-consent-row');
      if (row) row.classList.toggle('is-checked', ok);
      var statusEl = document.getElementById('diag-review-status');
      if (statusEl && !diagPreviewLoading) {
        statusEl.innerText = ok ? diagTxt('consentOk') : '';
      }
    }

    function closeDiagnosticsReview(e) {
      if (e && e.stopPropagation) e.stopPropagation();
      diagPreviewLoading = false;
      var modal = document.getElementById('diag-review-modal');
      if (modal) modal.style.display = 'none';
      var chk = document.getElementById('chk-diag-consent');
      if (chk) chk.checked = false;
      var row = document.getElementById('diag-consent-row');
      if (row) row.classList.remove('is-checked');
      var btn = document.getElementById('btn-diag-review-send');
      if (btn) btn.disabled = false;
      var st = document.getElementById('diag-review-status');
      if (st) st.innerText = '';
      window.__diagConsentOk = false;
      diagHasShot = false;
    }

    function confirmSendDiagnosticsReport() {
      if (diagPreviewLoading) return;
      var include = !!(diagHasShot && window.__diagConsentOk);
      var noteEl = document.getElementById('diag-note');
      var note = noteEl ? (noteEl.value || '') : '';
      closeDiagnosticsReview();
      diagLastSentToastAt = Date.now();
      showLauncherToast(diagTxt('send_toast'), 2200);
      if (window.AndroidBridge && typeof window.AndroidBridge.sendDiagnosticsReport === 'function') {
        window.AndroidBridge.sendDiagnosticsReport(note, include);
      }
    }

    function onDiagnosticsAutoChanged(v) {
      if (window.AndroidBridge && typeof window.AndroidBridge.setDiagnosticsAutoReports === 'function') {
        window.AndroidBridge.setDiagnosticsAutoReports(v);
      }
      var chk = document.getElementById('chk-diag-auto');
      if (chk) chk.checked = v;
      if (typeof updateDiagnosticsStatusText === 'function') updateDiagnosticsStatusText();
      showLauncherToast(v ? diagTxt('auto_on_toast') : diagTxt('auto_off_toast'), 2800);
    }

    function onDiagnosticsShotsChanged(v) {
      if (window.AndroidBridge && typeof window.AndroidBridge.setDiagnosticsAutoScreenshots === 'function') {
        window.AndroidBridge.setDiagnosticsAutoScreenshots(v);
      }
      showLauncherToast(v ? diagTxt('shots_on_toast') : diagTxt('shots_off_toast'), 2800);
    }

    function openPrivacyPolicy(e) {
      if (e && e.stopPropagation) e.stopPropagation();
      refreshDiagnosticsLanguage();
      var m = document.getElementById('privacy-modal');
      if (m) m.style.display = 'flex';
    }

    function closePrivacyPolicy(e) {
      if (e && e.stopPropagation) e.stopPropagation();
      var m = document.getElementById('privacy-modal');
      if (m) m.style.display = 'none';
    }

    window.onDiagnosticsStatus = function (jsonStr) {
      var status = 'idle';
      try {
        if (jsonStr) {
          var o = typeof jsonStr === 'string' ? JSON.parse(jsonStr) : jsonStr;
          status = o.state || 'idle';
          diagStatusMap[status] = o.message || '';
        }
      } catch (e) {}
      diagInfo = diagInfo || {};
      diagInfo.state = status;
      updateDiagnosticsStatusText();
      if (status === 'sent') { showLauncherToast(diagTxt('sent_toast'), 2600); }
      else if (status === 'error') { showLauncherToast(diagTxt('error_toast'), 4200); }
      else if (status === 'queued') { showLauncherToast(diagTxt('queued_toast'), 3600); }
      else if (status === 'not_configured') { showLauncherToast(diagTxt('not_configured_toast'), 3600); }
      else if (status === 'sending' && (Date.now() - diagLastSentToastAt > 1500)) {
        showLauncherToast(diagTxt('send_toast'), 2200);
      }
    };

    window.addEventListener('hashchange', function () {
      var hash = window.location.hash || '';
      if (hash === '#settings') { setTimeout(function () { if (typeof openSettings === 'function') openSettings(); }, 200); }
      if (hash === '#privacy') { setTimeout(function () { if (typeof openPrivacyPolicy === 'function') openPrivacyPolicy(); }, 200); }
    });

    /* ==========================================================================
       PHASE 1 INSTANT BOOT (HUD, Clock, Telemetry, Controls & Quick Apps)
       ============================================================================ */

/* ============================================================================
   PHASE 1 INSTANT BOOT (HUD, Clock, Telemetry, Controls & Quick Apps)
   ============================================================================ */
(function bootPhase1Hud() {
  // Weak-GPU heuristic for the studio blur (see shinewave-studio.css).
  try {
    var cores = navigator.hardwareConcurrency || 8;
    var mem = navigator.deviceMemory || 8;
    if (cores <= 4 || mem <= 2) document.documentElement.classList.add('titan-reduce-blur');
  } catch (e) {}
  autoFitViewport();
  startDigitalClock();
  setupInstantButtons();
  initSettingsExpanders();
  if (typeof initSettingsAutoSave === 'function') initSettingsAutoSave();
  loadSavedSettings();
  initDiagnosticsUi();
  updateFuelDisplays();
  updateTpmsOverallBadge();
  renderQuickAppsDeck();

  window.addEventListener('resize', function() {
    autoFitViewport();
    if (typeof window.onResize3D === 'function') window.onResize3D();
  });

  if (window.location.hash === '#settings') {
    setTimeout(() => { if (typeof openSettings === 'function') openSettings(); }, 200);
  } else if (window.location.hash === '#sunroof') {
    setTimeout(() => { if (typeof openSunroofModal === 'function') openSunroofModal(); }, 200);
  }

  window.__cockpitHudReady = true;
  window.__cockpitHudReadyMs = Math.round(performance.now());
  console.log('[CockpitUI] Phase 1 HUD interactive in ' + window.__cockpitHudReadyMs + 'ms');
})();

/* e30001 reliable resting .win11-expander-chev read: after 	ransition-duration:0; getPropertyValue; webkitTransform. */
window.titanChevronRestingTransform = function (cardOrChev) {
  var chev = null;
  if (cardOrChev) {
    if (cardOrChev.classList && cardOrChev.classList.contains('win11-expander-chev')) chev = cardOrChev;
    else chev = cardOrChev.querySelector ? cardOrChev.querySelector('.win11-expander-chev') : null;
  }
  if (!chev) return null;
  var prevTransition = chev.style.transition, prevDuration = chev.style.transitionDuration;
  chev.style.transition = 'none'; chev.style.transitionDuration = '0s';
  void chev.offsetWidth; /* force reflow to resting state */
  var cs = window.getComputedStyle(chev);
  var val = cs.getPropertyValue('transform') || cs.getPropertyValue('-webkit-transform') || cs.webkitTransform || 'none';
  chev.style.transition = prevTransition; chev.style.transitionDuration = prevDuration;
  return val;
};
/* e30001 robust inline fallback: guarantee resting arrow (down closed / up open) even if CSS !important is shadowed. */
(function () {
  function applyChevTransform(card, open) {
    if (!card) return;
    var chev = card.classList && card.classList.contains('win11-expander-chev') ? card : (card.querySelector ? card.querySelector('.win11-expander-chev') : null);
    if (!chev) return;
    if (chev.style.display === 'none' || card.classList.contains('master-off')) return;
    chev.style.setProperty('transform', open ? 'rotate(180deg)' : 'rotate(0deg)', 'important');
  }
  var orig = window.titanApplyExpanderState;
  if (typeof orig === 'function' && !orig.__chevWrapped) {
    window.titanApplyExpanderState = function (card, open) { orig(card, open); applyChevTransform(card, !!open); };
    window.titanApplyExpanderState.__chevWrapped = true;
  }
  /* wrap resting reader to fall back to resting rotation when computed 	ransform is 
one */
  var origRead = window.titanChevronRestingTransform;
  window.titanChevronRestingTransform = function (cardOrChev) {
    var chev = null;
    if (cardOrChev) { if (cardOrChev.classList && cardOrChev.classList.contains('win11-expander-chev')) chev = cardOrChev; else if (cardOrChev.querySelector) chev = cardOrChev.querySelector('.win11-expander-chev'); }
    var open = false;
    if (chev) { var card = chev.closest ? chev.closest('.win11-expander') : null; open = !!(card && card.classList.contains('open')); }
    var v = (typeof origRead === 'function') ? origRead(cardOrChev) : null;
    if (!v || v === 'none') {
      if (chev && (chev.style.display === 'none' || (chev.closest && chev.closest('.win11-expander') && chev.closest('.win11-expander').classList.contains('master-off')))) return 'none';
      return open ? 'rotate(180deg)' : 'rotate(0deg)';
    }
    return v;
  };
})();