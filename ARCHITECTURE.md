# Dongfeng Shine Launcher — Architecture & Engineering Guide

> Current version: see `android:versionName` in `AndroidManifest.xml` (the single source of truth).

## Overview
**Titan Cockpit Launcher** (`com.dongfeng.shinecockpit`) is a hybrid Android Head-Unit launcher (Android WebView + Three.js WebGL + native Qinggan CAN-Bus, Tuner, Bluetooth & MediaSession bridges) designed for a `960×1080` portrait dashboard display.

Starting in `v2.1.0`, **Shine Wave** is compiled directly into the launcher under `com.dongfeng.shinecockpit.shinewave.*`, replacing cross-app broadcasts/AIDL latency with direct in-process state callbacks.

Since **Release `v3.0.0`**, the native layer has been consolidated to a **unified architecture**: bounded `AppExecutors` (mainThread, telemetryExecutor, ioExecutor, networkExecutor), a split WebView → Native bridge (`ShineWaveJsBridge` for the media/radio engine and `CockpitJsBridge` for system/car/widgets/settings/maintenance — 88 `@JavascriptInterface` methods in total), a `TelemetryCoordinator` for CAN, trip, AVM and safety-alert logic, a `SettingsBackupController` for backup/restore, a unified `AppIconCache` with selective invalidation, and an `mPackageReceiver` app-change hook that refreshes widgets and notifies the WebView via `window.onInstalledAppsChanged`.

---

## Project Directory Layout

```text
DongfengShineApp/
├── AndroidManifest.xml                  # Launcher intent filters, permissions & services, and the app version
├── build_apk.ps1                        # Reproducible build pipeline (aapt -> javac -> dx -> zipalign -> apksigner)
├── README.md                            # Repository overview, build instructions, working rules & version plan
├── ARCHITECTURE.md                      # Architecture & cross-layer interface guide
├── CHANGELOG.md                         # Release history (newest at the top)
├── res/                                 # App icons & XML string resources
├── src/
│   ├── com/dongfeng/shinecockpit/
│   │   ├── MainActivity.java                   # WebView host & native orchestrator: WebView lifecycle, AndroidBridge JS contract, update hook
│   │   ├── AppExecutors.java                  # Bounded, named, priority executors: mainThread, telemetryExecutor, ioExecutor, networkExecutor
│   │   ├── CockpitJsBridge.java              # @JavascriptInterface WebView->Native bridge (58): system, car, widgets, settings, maintenance
│   │   ├── ShineWaveJsBridge.java            # @JavascriptInterface WebView->Native bridge (30): media/radio engine
│   │   ├── TelemetryCoordinator.java         # CAN loop, trip computer, AVM detection, fuel/tyre/speed alerts
│   │   ├── SettingsBackupController.java     # Settings backup/restore + extra backup data
│   │   ├── CanBusClient.java                   # Native CAN-Bus telemetry reader & vehicle command dispatcher (trunk speed interlock)
│   │   ├── CockpitMediaListenerService.java    # NotificationListener for active MediaSession metadata & art
│   │   ├── BootReceiver.java                   # Auto-start on boot / screen wake
│   │   ├── LauncherWatchdog.java               # Crash watchdog: restarts the launcher, falls back to the factory launcher on a crash loop
│   │   ├── FuelWarningMonitor.java             # Low-fuel popup rules: configurable levels (default 25% / 15%), per-trip mute & refuel reset
│   │   ├── FuelWarningVoice.java               # Spoken navigation-ducked TTS warnings, ToneGenerator alert chime & beep
│   │   ├── TyreWarningMonitor.java             # Indirect TPMS warning rules & wheel/system alerts with corner TPMS highlights
│   │   ├── SpeedAlertMonitor.java              # Fixed or Radarbot-adaptive speed alert (0s visual, 1.5s continuous beep, 4s ducked voice + cooldown)
│   │   ├── OfflineTimeKeeper.java              # Locks local timezone & monotonic clock guard against offline China-time fallback (no silent zone guessing)
│   │   ├── SteeringWheelKeyHandler.java        # Steering-wheel (SWC) keys for OEM and standard media key events
│   │   ├── AppRepository.java                  # Installed & OEM head-unit apps: list, icons, cache and launch
│   │   ├── TripComputer.java                   # Trip A / B: odometer distance, fuel used, time, avg/max speed, cost & 2h-parked Trip A auto-reset
│   │   ├── SystemControlHelper.java            # Wi-Fi / Bluetooth / cellular toggles, RAM cleanup with custom protected apps & free/total GB stats
│   │   ├── AudioSpectrumAnalyzer.java          # Live audio energy, bass beat and 16-band spectrum for the visualizers
│   │   ├── GitHubUpdateChecker.java            # In-app updater: current vs latest version dialog, percentage progress download & installer launch
│   │   ├── TitanDiagnostics.java               # Automatic error capture & user-consented diagnostic log/screenshot review
│   │   └── shinewave/                          # Integrated modular Shine Wave engine (all-source auto-play & continuous cross-folder USB playlist)
│   │       ├── core/
│   │       │   ├── AudioSourceType.java        # 5 audio source enum (LOCAL_MUSIC, BLUETOOTH, CAR_RADIO, INTERNET_RADIO, EXTERNAL_APP)
│   │       │   ├── RepeatMode.java             # OFF / ALL / ONE repeat modes
│   │       │   ├── PlaybackStateModel.java     # Unified immutable state snapshot for UI sync
│   │       │   ├── CallInterruptionManager.java# Phone call pause/resume & audio ducking
│   │       │   ├── QingganAudioPolicyBridge.java # Switches the car's hardware audio channel (avoids the "silent until OEM music opens" bug)
│   │       │   └── ShineWaveEngine.java        # Central orchestrator across all sources, queue, shuffle & repeat
│   │       ├── player/
│   │       │   └── NativeStreamPlayer.java     # Local/HTTP media playback engine & equalizer/visualizer tap
│   │       ├── local/
│   │       │   ├── LocalMusicScanner.java      # USB & storage folder/file scanner & queue builder
│   │       │   └── ArtworkCacheManager.java    # Embedded album-art extraction & caching
│   │       ├── bluetooth/
│   │       │   ├── QingganBtController.java    # Native Qinggan BT audio stream & control adapter
│   │       │   ├── AvrcpMetadataTracker.java   # Bluetooth AVRCP track metadata listener
│   │       │   └── OnlineCoverArtFetcher.java  # Async album-art lookup for BT metadata
│   │       ├── radio/
│   │       │   ├── FactoryRadioBridge.java     # Hardware tuner & Qinggan factory radio AIDL/service bridge
│   │       │   ├── FmAmTunerController.java    # FM/AM tuning, step & seek controller
│   │       │   ├── DabBrowserController.java   # DAB+ ensemble/station browser
│   │       │   ├── OemStationRepository.java   # OEM preset merge + custom station name persistence
│   │       │   └── RadioAudioPolicyRouter.java # OEM audio focus/routing policy for tuner sources
│   │       ├── internet/
│   │       │   ├── LocalStreamProxy.java       # On-device relay (127.0.0.1 only) that keeps one live radio stream open for fast starts
│   │       │   ├── RadioBrowserClient.java     # Online station search & directory client
│   │       │   └── RadioStationStore.java      # Saved Internet Radio favorites persistence
│   │       └── external/
│   │           └── ExternalPlayerRouter.java   # Filtered external media app discovery (downloaded media + stock Music)
│   └── com/qinggan/canbus/                     # AIDL/Parcelable CAN telemetry structures (AirConditionState, VehicleState)
└── assets/
    ├── app.html                                # Lean semantic shell (960×1080 viewport)
    ├── *.png                                   # Refined launcher icons, TPMS car top graphic (`tpms_car_top.png`) & overlay art
    ├── models/c65_car.glb                      # Binary 3D car model, loaded in Phase 2
    ├── textures/lights/                        # Headlight & tail-light textures for the 3D car
    ├── fonts/                                  # Local NotoSansArabic & PlusJakartaSans woff2 fonts
    ├── css/
    │   ├── cockpit-theme.css                   # Core HUD styling, pastel palette & modal glass animations
    │   ├── shinewave-card.css                  # Compact bottom player card (#swcard) & source drawer styling
    │   └── shinewave-studio.css                # Full-screen Shine Wave Studio pastel smoked-glass overlay
    └── js/
        ├── cockpit-core.js                     # Phase 1: Shared state, viewport scaler, I18N, Arabic-Indic digits & escapeHtml()
        ├── cockpit-ui.js                       # Phase 1: Instant HUD controllers, telemetry, apps, settings & CAN sync
        ├── shinewave-card.js                   # Phase 1: Audio widget UI, equalizer aura, source picker & desktop sim
        ├── shinewave-studio.js                 # Phase 1: Full Studio modal, pastel waveform, card-style time bar & simDb
        ├── cockpit-boot.js                     # Phase 2: Post-first-paint asynchronous loader for 3D pipeline
        ├── cockpit-3d.js                       # Phase 2: Three.js scene, shader glass, dynamic paint & freeze control
        ├── three.min.js                        # Three.js WebGL runtime
        ├── OrbitControls.js                    # 360° turntable camera controls (locally edited: touch-only listeners on touch screens)
        └── GLTFLoader.js                       # Binary GLTF parser
```

---

## Two-Phase Instant Boot Pipeline

To prevent synchronous parsing of `three.min.js`, `OrbitControls.js`, `GLTFLoader.js`, and the 3D car model (`models/c65_car.glb`) from delaying cold startup on Snapdragon head units, the launcher boots in two phases:

### Phase 1 — Instant Interactive HUD (`< 80 ms`)
1. `MainActivity.setupWebView()` initializes the WebView dark canvas background (`0xFF061014`).
2. `app.html` loads local CSS (`cockpit-theme.css`, `shinewave-card.css`, `shinewave-studio.css`) and local `woff2` fonts.
3. `cockpit-core.js`, `cockpit-ui.js`, `shinewave-card.js`, and `shinewave-studio.js` execute immediately without blocking on Three.js.
4. Clock, CAN telemetry cards, quick apps, and the `#swcard` audio widget become interactive on Frame 1.

### Phase 2 — Asynchronous 3D Vehicle Engine (Post-Paint)
1. Right after Phase 1 paints, `cockpit-boot.js` starts downloading `models/c65_car.glb` in the background and dynamically injects `three.min.js`, `OrbitControls.js`, `GLTFLoader.js`, and `cockpit-3d.js`.
2. When full-screen modals such as the Shine Wave Studio open, `window.setCar3DFrozen(true)` pauses the WebGL render loop to keep UI interactions silky smooth.

---

## Key Cross-Layer Interfaces (`window.AndroidBridge`)
- **Native → WebView:**
  - `window.onCanTelemetry(json)` updates speed, coolant, ambient temp, doors, lights, sunroof, locks, and TPMS.
  - `window.onShineWaveState(json)` updates `#swcard` and syncs the open Shine Wave Studio header, repeat, shuffle, metadata, and artwork.
  - `window.onShineWaveLocalData` / `onShineWaveRadioData` / `onShineWaveInternetData` / `onShineWaveAppsData` / `onShineWaveQueueData` populate Studio tabs asynchronously.
  - `applySavedSettingsJson(json)` restores persisted language, car personalization, and lock toggles.
- **WebView → Native (`window.AndroidBridge`):**
  - Vehicle: `postCanCommand(cmd, data)` (the trunk is refused above 0 km/h or when the speed cannot be read).
  - Apps & System: `launchApp(pkg)`, `getInstalledAppsJson()`, `getConnectivityStatusJson()`, `openConnectivitySettings(type)`, `setWifiEnabled(bool)`, `setBluetoothEnabled(bool)`, `cleanMemory()`, `getRamCleanExcludedApps()`, `setRamCleanExcludedApps(json)`, `dispatchSystemNav(action)`, `controlMedia(...)`, `seekMediaBy(sec)`.
  - Settings, Alerts & Maintenance: `saveSettings(json)`, `getSettings()`, `setDefaultLauncher()`, `backupSettings(json)`, `restoreSettings()`, `getExtraBackupDataJson()`, `restoreExtraBackupDataJson(json)`, `muteFuelWarningForTrip()`, `getAppVersionName()`, `setAutoBoot(bool)`, `isWatchdogEnabled()`, `setWatchdogEnabled(bool)`, `checkForUpdates()`.
  - Shine Wave Engine: `sendShineWaveCommand(cmd)`, `seekMediaTo(sec)`, `toggleShineWaveShuffle()`, `cycleShineWaveRepeat()`, `browseShineWaveLocal(...)`, `getShineWaveRadioState()`, `saveShineWaveRadioFavorite(freqKhz, name)`, `searchShineWaveInternetRadio(...)`, `getShineWaveExternalApps()`, `requestShineWaveQueue()`, `getAudioVisualizerData()`, plus the radio (`tuneShineWaveRadio`, `stepShineWaveRadio`, `seekShineWaveRadio`, `startShineWaveRadioAutoScan`, `playShineWaveDab`...) and queue/station helpers.
  - The complete, always-current list is every method marked `@JavascriptInterface` in `CockpitJsBridge.java` (58) and `ShineWaveJsBridge.java` (30); `CockpitJsBridge` extends `ShineWaveJsBridge`, together implementing all 88 WebView → Native bridge methods.

### Safety rules for the bridge
- The bridge can control the car, so the WebView may only show the launcher's own pages (`file:///android_asset/`); `MainActivity.isLauncherOwnPage()` refuses everything else, and universal file access is off.
- Any text that comes from outside (app names, station names, song titles, artists) must be shown with `escapeHtml()` or `textContent`, never inserted as raw HTML.
